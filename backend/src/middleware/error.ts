import type { ErrorRequestHandler, RequestHandler } from 'express';
import multer from 'multer';
import { config } from '../config.js';
import { HttpError } from '../utils/errors.js';

export const notFoundHandler: RequestHandler = (_req, res) => {
  res.status(404).json({ detail: 'Not Found' });
};

/** Converte qualquer erro no formato { detail } usado pela API original. */
export const errorHandler: ErrorRequestHandler = (err, _req, res, _next) => {
  if (err instanceof HttpError) {
    res.status(err.status).json({ detail: err.detail });
    return;
  }

  if (err instanceof multer.MulterError) {
    const detail =
      err.code === 'LIMIT_FILE_SIZE'
        ? `Arquivo muito grande. Limite de ${config.maxUploadSizeMb}MB.`
        : `Erro no upload: ${err.message}`;
    res.status(400).json({ detail });
    return;
  }

  // Erros do body-parser (JSON inválido, payload grande demais...) trazem `status` 4xx.
  const status = (err as { status?: number }).status;
  if (typeof status === 'number' && status >= 400 && status < 500) {
    res.status(status).json({ detail: status === 400 ? 'Invalid request body' : (err as Error).message });
    return;
  }

  console.error('Erro não tratado:', err);
  res.status(500).json({ detail: 'Internal Server Error' });
};
