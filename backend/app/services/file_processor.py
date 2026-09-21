"""Validação, armazenamento e extração de texto de currículos (PDF/DOCX)."""

from __future__ import annotations

import asyncio
import io
import logging
import uuid
from datetime import UTC, datetime
from pathlib import Path

from docx import Document
from fastapi import HTTPException
from pypdf import PdfReader

from app.core.config import Settings

logger = logging.getLogger(__name__)

RESUME_SUBDIR = "resumes"


def validate_file(filename: str, size: int, settings: Settings) -> None:
    """Valida extensão e tamanho antes de salvar."""
    ext = Path(filename or "").suffix.lower()
    if ext not in settings.allowed_resume_extensions:
        allowed = ", ".join(sorted(settings.allowed_resume_extensions))
        raise HTTPException(400, f"Tipo de arquivo não permitido. Use: {allowed}")
    if size > settings.max_upload_bytes:
        raise HTTPException(400, f"Arquivo muito grande. Limite de {settings.max_upload_size_mb}MB.")
    if size == 0:
        raise HTTPException(400, "Arquivo vazio.")


def _write(path: Path, content: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(content)


async def save_file(content: bytes, user_id: int, original_name: str, settings: Settings) -> str:
    """Salva o arquivo em ``UPLOAD_DIR/resumes`` e devolve o caminho. O nome é gerado pelo servidor."""
    stamp = datetime.now(UTC).strftime("%Y%m%d%H%M%S")
    filename = f"resume_{user_id}_{stamp}_{uuid.uuid4().hex[:8]}{Path(original_name).suffix.lower()}"
    path = settings.upload_dir / RESUME_SUBDIR / filename
    await asyncio.to_thread(_write, path, content)
    return str(path)


async def delete_file(path: str) -> None:
    await asyncio.to_thread(Path(path).unlink, True)


def _clean(text: str) -> str:
    # O PostgreSQL rejeita o caractere NUL (\x00) em colunas de texto, e PDFs às vezes o contêm.
    return text.replace("\x00", "").strip()


def _extract_pdf(content: bytes) -> str:
    reader = PdfReader(io.BytesIO(content))
    return "\n".join(page.extract_text() or "" for page in reader.pages)


def _extract_docx(content: bytes) -> str:
    document = Document(io.BytesIO(content))
    parts: list[str] = []
    # `iter_inner_content` preserva a ordem original de parágrafos e tabelas.
    for block in document.iter_inner_content():
        if hasattr(block, "rows"):  # Table
            for row in block.rows:
                parts.append(" ".join(cell.text for cell in row.cells if cell.text.strip()))
        else:  # Paragraph
            parts.append(block.text)
    return "\n".join(parts)


def extract_text_sync(filename: str, content: bytes) -> str:
    """Extrai o texto conforme a extensão. Falhas de leitura nunca derrubam o upload (retorna "")."""
    ext = Path(filename).suffix.lower()
    try:
        if ext == ".pdf":
            return _clean(_extract_pdf(content))
        if ext == ".docx":
            return _clean(_extract_docx(content))
    except Exception:
        logger.exception("Erro ao extrair texto de %s", filename)
    return ""


async def extract_text(filename: str, content: bytes) -> str:
    # Parsing de PDF/DOCX é CPU-bound: roda em thread.
    return await asyncio.to_thread(extract_text_sync, filename, content)
