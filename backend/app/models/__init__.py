"""Importar todos os modelos aqui garante que o Alembic os enxergue em `Base.metadata`."""

from app.models.application import Application
from app.models.conversation import Conversation
from app.models.enums import ApplicationStatus, InterviewStatus, UserType
from app.models.interview import Interview
from app.models.job import Job
from app.models.message import Message
from app.models.resume import Resume
from app.models.user import User

__all__ = [
    "Application",
    "ApplicationStatus",
    "Conversation",
    "Interview",
    "InterviewStatus",
    "Job",
    "Message",
    "Resume",
    "User",
    "UserType",
]
