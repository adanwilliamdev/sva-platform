import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import {
  calculateCompatibility,
  calculateSkillMatch,
  calculateTextSimilarity,
  extractKeywords,
  parseJsonField,
  skillsSimilar,
} from '../src/services/aiMatcher.js';

interface Golden {
  cases: Array<{
    name: string;
    resume: Record<string, string>;
    job: Record<string, string>;
    score: number;
    feedback: string;
    breakdown: { skill_match: number; text_similarity: number; matched_skills: number; total_skills: number; matched_skill_names: string[] };
  }>;
  fuzzy: Array<{ a: string; b: string; ratio: number }>;
}

// Valores gerados executando o AIMatcher original (Python + scikit-learn 1.8) sobre as mesmas entradas.
const golden: Golden = JSON.parse(readFileSync(new URL('./fixtures/matcher-golden.json', import.meta.url), 'utf8'));

describe('paridade com a versão Python (scikit-learn + difflib)', () => {
  it.each(golden.cases)('score idêntico: $name', (c) => {
    const [score, result] = calculateCompatibility(c.resume, c.job);
    expect(score).toBeCloseTo(c.score, 2);
    expect(result.breakdown.skill_match).toBeCloseTo(c.breakdown.skill_match, 2);
    expect(result.breakdown.text_similarity).toBeCloseTo(c.breakdown.text_similarity, 2);
    expect(result.breakdown.matched_skills).toBe(c.breakdown.matched_skills);
    expect(result.breakdown.total_skills).toBe(c.breakdown.total_skills);
    expect(result.breakdown.matched_skill_names).toEqual(c.breakdown.matched_skill_names);
    expect(result.feedback).toBe(c.feedback);
  });

  it.each(golden.fuzzy)('ratio difuso idêntico: "$a" ~ "$b"', ({ a, b, ratio }) => {
    // skillsSimilar devolve 1.0 para substring; o golden foi gerado pela mesma função Python.
    expect(skillsSimilar(a, b)).toBeCloseTo(ratio, 10);
  });
});

describe('extractKeywords / parseJsonField', () => {
  it('remove stopwords e palavras curtas', () => {
    const keywords = extractKeywords('Eu sou um desenvolvedor de sistemas com Python');
    expect(keywords).toContain('python');
    expect(keywords).not.toContain('de');
    expect(keywords).not.toContain('um');
  });

  it('lê lista JSON', () => {
    expect(parseJsonField('["Python", "Django"]')).toEqual(['Python', 'Django']);
  });

  it('cai para CSV quando não é JSON', () => {
    expect(parseJsonField('Python, Django, SQL')).toEqual(['Python', 'Django', 'SQL']);
  });

  it('trata vazio/nulo', () => {
    expect(parseJsonField(null)).toEqual([]);
    expect(parseJsonField('')).toEqual([]);
    expect(parseJsonField(undefined)).toEqual([]);
  });
});

describe('calculateSkillMatch', () => {
  it('match exato', () => {
    const [score, matched] = calculateSkillMatch(['Python', 'Django', 'SQL'], ['Python', 'Django']);
    expect(score).toBe(100);
    expect(new Set(matched)).toEqual(new Set(['Python', 'Django']));
  });

  it('match difuso reconhece nomes parciais ("Spring" ~ "Spring Boot")', () => {
    const [score] = calculateSkillMatch(['Spring', 'Java'], ['Spring Boot', 'Java']);
    expect(score).toBe(100);
  });

  it('sem sobreposição', () => {
    const [score, matched] = calculateSkillMatch(['Marketing'], ['Python']);
    expect(score).toBe(0);
    expect(matched).toEqual([]);
  });

  it('vaga sem skills retorna zero', () => {
    const [score] = calculateSkillMatch(['Python'], []);
    expect(score).toBe(0);
  });
});

describe('calculateTextSimilarity', () => {
  it('textos idênticos têm score alto', () => {
    const text = 'Desenvolvedor Python com experiência em Django e APIs REST';
    expect(calculateTextSimilarity(text, text)).toBeGreaterThan(90);
  });

  it('textos sem relação têm score baixo', () => {
    const score = calculateTextSimilarity(
      'Chef de cozinha especializado em confeitaria francesa',
      'Vaga para engenheiro de dados com Spark e Kafka',
    );
    expect(score).toBeLessThan(20);
  });

  it('strings vazias retornam zero', () => {
    expect(calculateTextSimilarity('', 'algo')).toBe(0);
    expect(calculateTextSimilarity('algo', '')).toBe(0);
    expect(calculateTextSimilarity(null, 'algo')).toBe(0);
  });
});

describe('calculateCompatibility', () => {
  it('pipeline completo', () => {
    const [score, result] = calculateCompatibility(
      {
        skills: '["Python", "Django", "SQL"]',
        experience: '["Dev Python - 3 anos"]',
        education: '["Ciencia da Computacao"]',
        raw_text: 'Desenvolvedor Python com experiencia em Django e APIs REST',
      },
      {
        title: 'Desenvolvedor Python',
        description: 'Vaga para desenvolvedor Python com Django e PostgreSQL',
        skills_required: '["Python", "Django", "PostgreSQL"]',
        requirements: '',
      },
    );
    expect(score).toBeGreaterThanOrEqual(0);
    expect(score).toBeLessThanOrEqual(100);
    expect(result.breakdown.total_skills).toBe(3);
    expect(result.feedback).toBeTruthy();
  });

  it('score limitado a 100', () => {
    const [score] = calculateCompatibility(
      { skills: '["Python"]', experience: '[]', education: '[]', raw_text: 'Python Python Python' },
      { title: 'Python', description: 'Python Python Python', skills_required: '["Python"]', requirements: '' },
    );
    expect(score).toBeLessThanOrEqual(100);
  });

  it('aceita campos nulos sem contaminar o texto com "null"', () => {
    const [score] = calculateCompatibility(
      { skills: '["Python"]', experience: null, education: null, raw_text: null },
      { title: 'Dev', description: 'Python', skills_required: '["Python"]', requirements: null },
    );
    expect(score).toBeGreaterThan(0);
  });
});
