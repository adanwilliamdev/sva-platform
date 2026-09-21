"""Notificações por e-mail (nova candidatura, mudança de status, entrevista agendada).

Sem ``SMTP_HOST`` os e-mails são apenas logados, então o projeto roda 100% local sem servidor de
e-mail; em produção basta preencher as variáveis ``SMTP_*``. Falhas de envio nunca derrubam o
fluxo principal da API (as funções são chamadas via ``BackgroundTasks``, depois da resposta).
"""

from __future__ import annotations

import logging
from datetime import datetime
from email.message import EmailMessage
from zoneinfo import ZoneInfo

import aiosmtplib

from app.core.config import Settings

logger = logging.getLogger(__name__)

STATUS_LABELS = {
    "pending": "pendente",
    "reviewed": "em análise",
    "accepted": "aprovada",
    "rejected": "rejeitada",
}


async def send_email(settings: Settings, to: str, subject: str, body: str) -> bool:
    if not settings.notifications_enabled:
        return False

    if not settings.smtp_host:
        logger.info("📧 [notificação simulada] Para: %s | Assunto: %s\n%s\n", to, subject, body)
        return True

    message = EmailMessage()
    message["From"] = settings.smtp_from
    message["To"] = to
    message["Subject"] = subject
    message.set_content(body)
    try:
        await aiosmtplib.send(
            message,
            hostname=settings.smtp_host,
            port=settings.smtp_port,
            username=settings.smtp_user,
            password=settings.smtp_password,
            use_tls=settings.smtp_port == 465,
            start_tls=settings.smtp_port != 465,
            timeout=15,
        )
    except Exception:
        logger.exception("⚠️ Falha ao enviar e-mail para %s", to)
        return False
    return True


async def notify_new_application(
    settings: Settings, recruiter_email: str, candidate_name: str, job_title: str, score: float
) -> None:
    await send_email(
        settings,
        recruiter_email,
        f"Nova candidatura para {job_title}",
        f'Olá!\n\n{candidate_name} se candidatou para a vaga "{job_title}".\n'
        f"Score de compatibilidade: {score:.0f}%.\n\n"
        "Acesse a plataforma para revisar o currículo.",
    )


async def notify_application_status_change(
    settings: Settings, candidate_email: str, job_title: str, status: str
) -> None:
    await send_email(
        settings,
        candidate_email,
        f"Atualização da sua candidatura - {job_title}",
        f'Olá!\n\nO status da sua candidatura para "{job_title}" mudou para: '
        f"{STATUS_LABELS.get(status, status)}.\n\nAcesse a plataforma para mais detalhes.",
    )


def format_interview_date(value: datetime, timezone: str) -> str:
    """Formata a data no fuso configurado (padrão America/Sao_Paulo): 01/09/2026 14:00."""
    return value.astimezone(ZoneInfo(timezone)).strftime("%d/%m/%Y %H:%M")


async def notify_interview_scheduled(
    settings: Settings, candidate_email: str, job_title: str, scheduled_at: datetime, location: str | None
) -> None:
    when = format_interview_date(scheduled_at, settings.notification_timezone)
    await send_email(
        settings,
        candidate_email,
        f"Entrevista agendada - {job_title}",
        f'Olá!\n\nSua entrevista para a vaga "{job_title}" foi agendada para {when}.\n'
        f"Local/Link: {location or 'a definir (verifique a plataforma)'}\n\nBoa sorte!",
    )
