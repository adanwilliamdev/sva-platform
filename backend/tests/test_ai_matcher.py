"""Paridade com a versão original (Python + scikit-learn + difflib) e casos de borda."""

from __future__ import annotations

import json
from pathlib import Path

import pytest

from app.services.ai_matcher import (
    JobData,
    ResumeData,
    calculate_compatibility,
    calculate_skill_match,
    calculate_text_similarity,
    extract_keywords,
    parse_json_field,
    round2,
    skills_similar,
)

GOLDEN = json.loads((Path(__file__).parent / "fixtures" / "matcher-golden.json").read_text())


@pytest.mark.parametrize("case", GOLDEN["cases"], ids=lambda c: c["name"])
def test_score_identical_to_sklearn_reference(case: dict) -> None:
    result = calculate_compatibility(ResumeData(**case["resume"]), JobData(**case["job"]))
    expected = case["breakdown"]
    assert result.score == case["score"]
    assert result.breakdown.skill_match == expected["skill_match"]
    assert result.breakdown.text_similarity == expected["text_similarity"]
    assert result.breakdown.matched_skills == expected["matched_skills"]
    assert result.breakdown.total_skills == expected["total_skills"]
    assert result.breakdown.matched_skill_names == expected["matched_skill_names"]
    assert result.feedback == case["feedback"]


@pytest.mark.parametrize("case", GOLDEN["fuzzy"], ids=lambda c: f"{c['a']}~{c['b']}")
def test_fuzzy_ratio_identical_to_difflib_reference(case: dict) -> None:
    assert skills_similar(case["a"], case["b"]) == pytest.approx(case["ratio"], abs=1e-10)


def test_extract_keywords_removes_stopwords_and_short_words() -> None:
    keywords = extract_keywords("Eu sou um desenvolvedor de sistemas com Python")
    assert "python" in keywords
    assert "de" not in keywords
    assert "um" not in keywords


def test_parse_json_field() -> None:
    assert parse_json_field('["Python", "Django"]') == ["Python", "Django"]
    assert parse_json_field("Python, Django, SQL") == ["Python", "Django", "SQL"]  # cai para CSV
    assert parse_json_field(None) == []
    assert parse_json_field("") == []
    assert parse_json_field('"Python"') == ["Python"]
    assert parse_json_field("42") == []


def test_round2_rounds_half_up_like_js() -> None:
    assert round2(0.125) == 0.13  # round() do Python daria 0.12
    assert round2(2.675) == 2.68
    assert round2(79.049) == 79.05


class TestSkillMatch:
    def test_exact(self) -> None:
        score, matched = calculate_skill_match(["Python", "Django", "SQL"], ["Python", "Django"])
        assert score == 100
        assert set(matched) == {"Python", "Django"}

    def test_fuzzy_partial_names(self) -> None:
        score, _ = calculate_skill_match(["Spring", "Java"], ["Spring Boot", "Java"])
        assert score == 100

    def test_no_overlap(self) -> None:
        assert calculate_skill_match(["Marketing"], ["Python"]) == (0, [])

    def test_job_without_skills(self) -> None:
        assert calculate_skill_match(["Python"], []) == (0.0, [])

    def test_resume_without_skills(self) -> None:
        assert calculate_skill_match([], ["Python"]) == (0.0, [])


class TestTextSimilarity:
    def test_identical_texts_score_high(self) -> None:
        text = "Desenvolvedor Python com experiência em Django e APIs REST"
        assert calculate_text_similarity(text, text) > 90

    def test_unrelated_texts_score_low(self) -> None:
        score = calculate_text_similarity(
            "Chef de cozinha especializado em confeitaria francesa",
            "Vaga para engenheiro de dados com Spark e Kafka",
        )
        assert score < 20

    def test_empty_inputs(self) -> None:
        assert calculate_text_similarity("", "algo") == 0
        assert calculate_text_similarity("algo", "") == 0
        assert calculate_text_similarity(None, "algo") == 0


class TestCompatibility:
    def test_full_pipeline(self) -> None:
        result = calculate_compatibility(
            ResumeData(
                skills='["Python", "Django", "SQL"]',
                experience='["Dev Python - 3 anos"]',
                education='["Ciencia da Computacao"]',
                raw_text="Desenvolvedor Python com experiencia em Django e APIs REST",
            ),
            JobData(
                title="Desenvolvedor Python",
                description="Vaga para desenvolvedor Python com Django e PostgreSQL",
                skills_required='["Python", "Django", "PostgreSQL"]',
                requirements="",
            ),
        )
        assert 0 <= result.score <= 100
        assert result.breakdown.total_skills == 3
        assert result.feedback

    def test_score_is_capped_at_100(self) -> None:
        result = calculate_compatibility(
            ResumeData(skills='["Python"]', experience="[]", education="[]", raw_text="Python Python Python"),
            JobData(
                title="Python",
                description="Python Python Python",
                skills_required='["Python"]',
                requirements="",
            ),
        )
        assert result.score <= 100

    def test_null_fields_do_not_pollute_text_with_none(self) -> None:
        result = calculate_compatibility(
            ResumeData(skills='["Python"]'),
            JobData(title="Dev", description="Python", skills_required='["Python"]'),
        )
        assert result.score > 0
