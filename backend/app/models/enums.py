from __future__ import annotations

from enum import StrEnum

from sqlalchemy import Enum as SAEnum


class UserType(StrEnum):
    CANDIDATE = "candidate"
    RECRUITER = "recruiter"


class ApplicationStatus(StrEnum):
    PENDING = "pending"
    REVIEWED = "reviewed"
    ACCEPTED = "accepted"
    REJECTED = "rejected"


class InterviewStatus(StrEnum):
    SCHEDULED = "scheduled"
    COMPLETED = "completed"
    CANCELLED = "cancelled"


def enum_column(enum_cls: type[StrEnum], name: str) -> SAEnum:
    """Coluna VARCHAR + CHECK constraint (sem tipo ENUM nativo, que complica migrações).

    ``values_callable`` grava o *valor* ("candidate") e não o nome do membro ("CANDIDATE").
    """
    return SAEnum(
        enum_cls,
        name=name,
        native_enum=False,
        create_constraint=True,
        length=20,
        values_callable=lambda cls: [member.value for member in cls],
    )
