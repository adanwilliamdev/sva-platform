"""Motor de compatibilidade candidato x vaga.

* similaridade textual: TF-IDF (unigramas + bigramas) + cosseno, reproduzindo os defaults do
  ``TfidfVectorizer`` do scikit-learn (idf suavizado, tf bruto, norma L2) sem depender dele;
* habilidades: matching difuso (``difflib.SequenceMatcher``) com limiar de 0.75, que reconhece
  "Spring" ~ "Spring Boot" e pequenos erros de digitação.

Roda 100% local, sem API externa. As funções são puras (CPU-bound e rápidas para os tamanhos
envolvidos), então podem ser chamadas direto dos endpoints.
"""

from __future__ import annotations

import json
import math
import re
import sys
from collections import Counter
from dataclasses import dataclass, field
from difflib import SequenceMatcher
from itertools import pairwise

PT_STOPWORDS: frozenset[str] = frozenset(
    """
    a e o que de da do em um para com não uma os as seu sua seus suas por mais menos muito pouco
    todo toda sempre nunca cada como quando onde quem porque então assim mas ou pois se já ainda
    também apenas sob sobre após antes durante dentro fora sem entre através contra depois novo nova
    antigo antiga grande pequeno melhor pior bom ruim ser estar ter haver poder dever querer fazer
    ano anos trabalho empresa empresas cargo equipe projeto projetos nos na no às ao aos pelo pela
    este esta isso aquele aquela the and for with
    """.split()  # noqa: SIM905  (lista longa: fica mais legível como texto corrido)
)

FUZZY_MATCH_THRESHOLD = 0.75  # 0-1: quão parecidas duas skills precisam ser

# Mesmo padrão do scikit-learn: palavras com 2+ caracteres (Unicode).
_TOKEN_RE = re.compile(r"\b\w\w+\b")
_PUNCT_RE = re.compile(r"[^\w\s]")


@dataclass(slots=True)
class ResumeData:
    skills: str | None = None
    experience: str | None = None
    education: str | None = None
    raw_text: str | None = None


@dataclass(slots=True)
class JobData:
    title: str | None = None
    description: str | None = None
    skills_required: str | None = None
    requirements: str | None = None


@dataclass(slots=True)
class MatchBreakdown:
    skill_match: float
    text_similarity: float
    matched_skills: int
    total_skills: int
    matched_skill_names: list[str] = field(default_factory=list)
    job_skills: list[str] = field(default_factory=list)
    resume_skills: list[str] = field(default_factory=list)


@dataclass(slots=True)
class MatchResult:
    score: float
    feedback: str
    breakdown: MatchBreakdown


def round2(value: float) -> float:
    """Arredonda em 2 casas com "meio para cima" (como o Math.round do JS), não o "banker's rounding"."""
    return math.floor((value + sys.float_info.epsilon) * 100 + 0.5) / 100


def extract_keywords(text: str | None) -> list[str]:
    """Extrai palavras-chave relevantes (sem stopwords e sem palavras curtas)."""
    if not text:
        return []
    cleaned = _PUNCT_RE.sub(" ", text.lower())
    return [w for w in cleaned.split() if len(w) > 2 and w not in PT_STOPWORDS]


def parse_json_field(field_value: str | None) -> list[str]:
    """Converte campo JSON (ou string separada por vírgula) em lista de strings."""
    if not field_value:
        return []
    try:
        data = json.loads(field_value)
    except (json.JSONDecodeError, ValueError):
        return [item.strip() for item in field_value.split(",") if item.strip()]
    if isinstance(data, list):
        return [str(x) for x in data]
    if isinstance(data, str):
        return [data]
    return []


def skills_similar(a: str, b: str) -> float:
    """Similaridade difusa entre dois nomes de skill (0-1)."""
    x, y = a.lower().strip(), b.lower().strip()
    if not x or not y:
        return 0.0
    if x == y or x in y or y in x:
        return 1.0
    return SequenceMatcher(None, x, y, autojunk=False).ratio()


def calculate_skill_match(resume_skills: list[str], job_skills: list[str]) -> tuple[float, list[str]]:
    """% de habilidades da vaga cobertas pelo currículo, com matching difuso."""
    if not job_skills:
        return 0.0, []
    matched = [
        job_skill
        for job_skill in job_skills
        if max((skills_similar(job_skill, r) for r in resume_skills), default=0.0) >= FUZZY_MATCH_THRESHOLD
    ]
    return len(matched) / len(job_skills) * 100, matched


# --- TF-IDF + cosseno (equivalente ao TfidfVectorizer(ngram_range=(1, 2)) do sklearn) -------------


def _analyze(text: str) -> list[str]:
    """Unigramas + bigramas, formados depois da remoção das stopwords (como no sklearn)."""
    tokens = [t for t in _TOKEN_RE.findall(text.lower()) if t not in PT_STOPWORDS]
    return tokens + [f"{a} {b}" for a, b in pairwise(tokens)]


def calculate_text_similarity(resume_text: str | None, job_text: str | None) -> float:
    """Similaridade (0-100) entre o texto do currículo e o da vaga.

    idf = ln((1 + n) / (1 + df)) + 1 (suavizado), tf = contagem bruta, vetores com norma L2.
    """
    resume = (resume_text or "").strip()
    job = (job_text or "").strip()
    if not resume or not job:
        return 0.0

    docs = [Counter(_analyze(resume)), Counter(_analyze(job))]
    vocabulary = set(docs[0]) | set(docs[1])
    if not vocabulary:  # corpus vazio após remoção de stopwords
        return 0.0

    n = len(docs)
    vectors: list[dict[str, float]] = [{}, {}]
    for term in vocabulary:
        df = sum(1 for d in docs if term in d)
        idf = math.log((1 + n) / (1 + df)) + 1
        for i, d in enumerate(docs):
            if d[term]:
                vectors[i][term] = d[term] * idf

    norm_a = math.sqrt(sum(w * w for w in vectors[0].values()))
    norm_b = math.sqrt(sum(w * w for w in vectors[1].values()))
    if norm_a == 0 or norm_b == 0:
        return 0.0

    dot = sum(w * vectors[1].get(term, 0.0) for term, w in vectors[0].items())
    return round2(dot / (norm_a * norm_b) * 100)


def calculate_compatibility(resume: ResumeData, job: JobData) -> MatchResult:
    """Score de compatibilidade completo entre currículo e vaga (0-100)."""
    resume_skills = parse_json_field(resume.skills)
    job_skills = parse_json_field(job.skills_required)
    resume_experience = parse_json_field(resume.experience)
    resume_education = parse_json_field(resume.education)

    resume_full_text = " ".join(
        [
            " ".join(resume_skills),
            " ".join(resume_experience),
            " ".join(resume_education),
            resume.raw_text or "",
        ]
    )
    job_full_text = " ".join(
        [job.title or "", job.description or "", " ".join(job_skills), job.requirements or ""]
    )

    skill_score, matched_skills = calculate_skill_match(resume_skills, job_skills)
    text_score = calculate_text_similarity(resume_full_text, job_full_text)

    final_score = round2(min(skill_score * 0.6 + text_score * 0.4, 100))

    total, matched = len(job_skills), len(matched_skills)
    if final_score >= 80:
        feedback = "Excelente compatibilidade! O candidato é altamente recomendado."
    elif final_score >= 60:
        feedback = f"Boa compatibilidade. {matched}/{total} habilidades correspondentes."
    elif final_score >= 40:
        feedback = f"Compatibilidade moderada. {matched}/{total} habilidades correspondem."
    else:
        feedback = "Baixa compatibilidade. O candidato pode não ser adequado."

    return MatchResult(
        score=final_score,
        feedback=feedback,
        breakdown=MatchBreakdown(
            skill_match=round2(skill_score),
            text_similarity=round2(text_score),
            matched_skills=matched,
            total_skills=total,
            matched_skill_names=matched_skills,
            job_skills=job_skills,
            resume_skills=resume_skills,
        ),
    )
