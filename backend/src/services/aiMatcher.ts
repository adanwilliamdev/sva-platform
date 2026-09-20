import { ratio } from '../utils/difflib.js';
import { round2 } from '../utils/serializers.js';

/**
 * Motor de compatibilidade candidato x vaga (port do ai_matcher.py).
 *
 *  - similaridade textual: TF-IDF (unigramas + bigramas) + cosseno, reproduzindo os
 *    defaults do `TfidfVectorizer` do scikit-learn (idf suavizado, norma L2);
 *  - habilidades: matching difuso (SequenceMatcher) com limiar de 0.75, que reconhece
 *    "Spring" ~ "Spring Boot" e pequenos erros de digitação.
 *
 * Roda 100% local, sem API externa.
 */

// Stopwords em português (mesma lista da versão Python)
export const PT_STOPWORDS: ReadonlySet<string> = new Set([
  'a', 'e', 'o', 'que', 'de', 'da', 'do', 'em', 'um', 'para', 'com', 'não', 'uma', 'os', 'as',
  'seu', 'sua', 'seus', 'suas', 'por', 'mais', 'menos', 'muito', 'pouco', 'todo', 'toda',
  'sempre', 'nunca', 'cada', 'como', 'quando', 'onde', 'quem', 'porque', 'então', 'assim',
  'mas', 'ou', 'pois', 'se', 'já', 'ainda', 'também', 'apenas', 'sob', 'sobre', 'após',
  'antes', 'durante', 'dentro', 'fora', 'sem', 'entre', 'através', 'contra',
  'depois', 'novo', 'nova', 'antigo', 'antiga', 'grande', 'pequeno', 'melhor', 'pior',
  'bom', 'ruim', 'ser', 'estar', 'ter', 'haver', 'poder', 'dever', 'querer', 'fazer',
  'ano', 'anos', 'trabalho', 'empresa', 'empresas', 'cargo', 'equipe', 'projeto', 'projetos',
  'nos', 'na', 'no', 'às', 'ao', 'aos', 'pelo', 'pela', 'este', 'esta', 'isso', 'aquele',
  'aquela', 'the', 'and', 'for', 'with',
]);

export const FUZZY_MATCH_THRESHOLD = 0.75; // 0-1, quão parecidas duas skills precisam ser

export interface ResumeData {
  skills?: string | null;
  experience?: string | null;
  education?: string | null;
  raw_text?: string | null;
}

export interface JobData {
  title?: string | null;
  description?: string | null;
  skills_required?: string | null;
  requirements?: string | null;
}

export interface MatchResult {
  score: number;
  feedback: string;
  breakdown: {
    skill_match: number;
    text_similarity: number;
    matched_skills: number;
    total_skills: number;
    matched_skill_names: string[];
    job_skills: string[];
    resume_skills: string[];
  };
}

/** Extrai palavras-chave relevantes (sem stopwords e sem palavras curtas). */
export function extractKeywords(text: string | null | undefined): string[] {
  if (!text) return [];
  return text
    .toLowerCase()
    .replace(/[^\p{L}\p{N}_\s]/gu, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 2 && !PT_STOPWORDS.has(w));
}

/** Converte campo JSON (ou string separada por vírgula) em lista de strings. */
export function parseJsonField(field: string | null | undefined): string[] {
  if (!field) return [];
  try {
    const data: unknown = JSON.parse(field);
    if (Array.isArray(data)) return data.map((x) => String(x));
    if (typeof data === 'string') return [data];
    return [];
  } catch {
    return field
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean);
  }
}

/** Similaridade difusa entre dois nomes de skill (0-1). */
export function skillsSimilar(a: string, b: string): number {
  const x = a.toLowerCase().trim();
  const y = b.toLowerCase().trim();
  if (!x || !y) return 0;
  if (x === y || x.includes(y) || y.includes(x)) return 1;
  return ratio(x, y);
}

/**
 * % de habilidades da vaga cobertas pelo currículo, com matching difuso.
 * Retorna também as skills da vaga que foram encontradas.
 */
export function calculateSkillMatch(resumeSkills: string[], jobSkills: string[]): [number, string[]] {
  if (jobSkills.length === 0) return [0, []];

  const matched = jobSkills.filter((jobSkill) => {
    const best = resumeSkills.reduce((max, r) => Math.max(max, skillsSimilar(jobSkill, r)), 0);
    return best >= FUZZY_MATCH_THRESHOLD;
  });

  return [(matched.length / jobSkills.length) * 100, matched];
}

// ---------------------------------------------------------------------------
// TF-IDF + cosseno (equivalente ao TfidfVectorizer(ngram_range=(1, 2)) do sklearn)
// ---------------------------------------------------------------------------

/** Tokens de 2+ caracteres alfanuméricos (token_pattern padrão do sklearn: \b\w\w+\b). */
function tokenize(text: string): string[] {
  return text.toLowerCase().match(/[\p{L}\p{N}_]{2,}/gu) ?? [];
}

/** Unigramas + bigramas, formados depois da remoção das stopwords (como no sklearn). */
function analyze(text: string): string[] {
  const tokens = tokenize(text).filter((t) => !PT_STOPWORDS.has(t));
  const terms = [...tokens];
  for (let i = 0; i < tokens.length - 1; i++) terms.push(`${tokens[i]} ${tokens[i + 1]}`);
  return terms;
}

function countTerms(terms: string[]): Map<string, number> {
  const counts = new Map<string, number>();
  for (const t of terms) counts.set(t, (counts.get(t) ?? 0) + 1);
  return counts;
}

/**
 * Similaridade (0-100) entre o texto do currículo e o da vaga.
 * idf = ln((1 + n) / (1 + df)) + 1 (suavizado), tf = contagem bruta, vetores com norma L2.
 */
export function calculateTextSimilarity(resumeText: string | null | undefined, jobText: string | null | undefined): number {
  const resume = (resumeText ?? '').trim();
  const job = (jobText ?? '').trim();
  if (!resume || !job) return 0;

  const docs = [countTerms(analyze(resume)), countTerms(analyze(job))];
  const vocabulary = new Set<string>([...docs[0]!.keys(), ...docs[1]!.keys()]);
  if (vocabulary.size === 0) return 0; // corpus vazio após remoção de stopwords

  const n = docs.length;
  const vectors = docs.map(() => new Map<string, number>());
  for (const term of vocabulary) {
    const df = docs.filter((d) => d.has(term)).length;
    const idf = Math.log((1 + n) / (1 + df)) + 1;
    docs.forEach((d, i) => {
      const tf = d.get(term);
      if (tf) vectors[i]!.set(term, tf * idf);
    });
  }

  const norm = (v: Map<string, number>) => Math.sqrt([...v.values()].reduce((s, x) => s + x * x, 0));
  const [va, vb] = vectors as [Map<string, number>, Map<string, number>];
  const na = norm(va);
  const nb = norm(vb);
  if (na === 0 || nb === 0) return 0;

  let dot = 0;
  for (const [term, weight] of va) dot += weight * (vb.get(term) ?? 0);
  return round2((dot / (na * nb)) * 100);
}

/** Score de compatibilidade completo entre currículo e vaga (0-100). */
export function calculateCompatibility(resume: ResumeData, job: JobData): [number, MatchResult] {
  const resumeSkills = parseJsonField(resume.skills);
  const jobSkills = parseJsonField(job.skills_required);
  const resumeExperience = parseJsonField(resume.experience);
  const resumeEducation = parseJsonField(resume.education);

  const resumeFullText = [
    resumeSkills.join(' '),
    resumeExperience.join(' '),
    resumeEducation.join(' '),
    resume.raw_text ?? '',
  ].join(' ');
  const jobFullText = [job.title ?? '', job.description ?? '', jobSkills.join(' '), job.requirements ?? ''].join(' ');

  const [skillScore, matchedSkills] = calculateSkillMatch(resumeSkills, jobSkills);
  const textScore = calculateTextSimilarity(resumeFullText, jobFullText);

  const finalScore = round2(Math.min(skillScore * 0.6 + textScore * 0.4, 100));

  const totalSkills = jobSkills.length;
  const matchedCount = matchedSkills.length;

  let feedback: string;
  if (finalScore >= 80) feedback = 'Excelente compatibilidade! O candidato é altamente recomendado.';
  else if (finalScore >= 60) feedback = `Boa compatibilidade. ${matchedCount}/${totalSkills} habilidades correspondentes.`;
  else if (finalScore >= 40) feedback = `Compatibilidade moderada. ${matchedCount}/${totalSkills} habilidades correspondem.`;
  else feedback = 'Baixa compatibilidade. O candidato pode não ser adequado.';

  return [
    finalScore,
    {
      score: finalScore,
      feedback,
      breakdown: {
        skill_match: round2(skillScore),
        text_similarity: round2(textScore),
        matched_skills: matchedCount,
        total_skills: totalSkills,
        matched_skill_names: matchedSkills,
        job_skills: jobSkills,
        resume_skills: resumeSkills,
      },
    },
  ];
}
