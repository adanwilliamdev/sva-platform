"""Popula o banco com usuários e vagas de demonstração.

Uso: ``python -m app.seed`` (idempotente: só popula se o usuário demo ainda não existir).
"""

from __future__ import annotations

import asyncio
import json
import logging

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.core.config import Settings, get_settings
from app.core.security import hash_password
from app.db.session import create_engine, create_sessionmaker
from app.models import Application, ApplicationStatus, Job, Resume, User, UserType
from app.services.ai_matcher import JobData, ResumeData, calculate_compatibility

logger = logging.getLogger("sva.seed")

CANDIDATE_SKILLS = ["Java", "Spring Boot", "React", "SQL", "JavaScript", "Docker", "AWS"]

DEMO_JOBS = [
    {
        "title": "Desenvolvedor Java Full Stack",
        "company": "TechNova Solutions",
        "description": "Vaga para desenvolvedor Java com Spring Boot e React",
        "skills_required": ["Java", "Spring Boot", "React", "SQL"],
        "requirements": ["Experiência com Java 8+", "Conhecimento em Spring Boot"],
        "location": "Remoto",
        "salary_range": "R$ 8.000 - R$ 12.000",
    },
    {
        "title": "Desenvolvedor Python Pleno",
        "company": "DataLab",
        "description": "Vaga para desenvolvedor Python com Django",
        "skills_required": ["Python", "Django", "PostgreSQL"],
        "requirements": ["Experiência com Django", "Conhecimento em PostgreSQL"],
        "location": "São Paulo",
        "salary_range": "R$ 7.000 - R$ 10.000",
    },
    {
        "title": "Analista de Dados",
        "company": "DataCorp",
        "description": "Vaga para analista de dados com SQL e Python",
        "skills_required": ["SQL", "Python", "Power BI"],
        "requirements": ["Experiência com SQL", "Conhecimento em Power BI"],
        "location": "Remoto",
        "salary_range": "R$ 6.000 - R$ 9.000",
    },
]


async def seed_database(sessionmaker: async_sessionmaker[AsyncSession], settings: Settings) -> bool:
    """Retorna ``True`` se populou o banco, ``False`` se ele já estava populado."""
    async with sessionmaker() as db:
        if await db.scalar(select(User.id).where(User.username == "recrutador")):
            logger.info("⚠️ Banco já populado. Pulando seed...")
            return False

        password_hash = await hash_password("123456", settings)
        recruiter = User(
            username="recrutador",
            email="recrutador@teste.com",
            full_name="Recrutador Teste",
            hashed_password=password_hash,
            user_type=UserType.RECRUITER,
        )
        candidate = User(
            username="adan",
            email="adan@teste.com",
            full_name="Adan William",
            hashed_password=password_hash,
            user_type=UserType.CANDIDATE,
        )
        db.add_all([recruiter, candidate])
        await db.flush()

        resume = Resume(
            user_id=candidate.id,
            title="Desenvolvedor Java",
            skills=json.dumps(CANDIDATE_SKILLS),
            experience=json.dumps(["Empresa XPTO - Desenvolvedor Java (2022-2024)"]),
            education=json.dumps(["Universidade Federal - Bacharelado em Computação"]),
            raw_text=(
                "Experiência com desenvolvimento de aplicações web usando Java, Spring Boot, React, "
                "SQL e banco de dados."
            ),
        )
        db.add(resume)
        await db.flush()

        for spec in DEMO_JOBS:
            job = Job(
                recruiter_id=recruiter.id,
                title=spec["title"],
                company=spec["company"],
                description=spec["description"],
                skills_required=json.dumps(spec["skills_required"]),
                requirements=json.dumps(spec["requirements"]),
                location=spec["location"],
                salary_range=spec["salary_range"],
            )
            db.add(job)
            await db.flush()

            # Usa o mesmo motor de matching da aplicação, para os dados de demo serem coerentes.
            result = calculate_compatibility(
                ResumeData(resume.skills, resume.experience, resume.education, resume.raw_text),
                JobData(job.title, job.description, job.skills_required, job.requirements),
            )
            db.add(
                Application(
                    job_id=job.id,
                    resume_id=resume.id,
                    candidate_id=candidate.id,
                    compatibility_score=result.score,
                    status=ApplicationStatus.PENDING,
                )
            )
            logger.info("  ✅ %s: %s%%", job.title, result.score)

        await db.commit()

    logger.info(
        "🎉 Banco populado! Credenciais: recrutador / 123456 (recrutador) e adan / 123456 (candidato)"
    )
    return True


async def main() -> None:
    settings = get_settings()
    engine = create_engine(settings)
    try:
        await seed_database(create_sessionmaker(engine), settings)
    finally:
        await engine.dispose()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(message)s")
    asyncio.run(main())
