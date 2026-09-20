import { randomUUID } from 'node:crypto';
import { mkdir, writeFile } from 'node:fs/promises';
import { extname, join } from 'node:path';
import mammoth from 'mammoth';
import { extractText as extractPdfText, getDocumentProxy } from 'unpdf';
import { config } from '../config.js';
import { badRequest } from '../utils/errors.js';

const RESUME_SUBDIR = 'resumes';

/**
 * Valida extensão e tamanho antes de salvar. (O limite de tamanho também é imposto pelo
 * multer durante o upload; aqui garantimos a mensagem e o caso de arquivo vazio.)
 */
export function validateFile(filename: string, size: number): void {
  const ext = extname(filename || '').toLowerCase();
  if (!config.allowedResumeExtensions.includes(ext)) {
    throw badRequest(
      `Tipo de arquivo não permitido. Use: ${[...config.allowedResumeExtensions].sort().join(', ')}`,
    );
  }
  if (size > config.maxUploadSizeMb * 1024 * 1024) {
    throw badRequest(`Arquivo muito grande. Limite de ${config.maxUploadSizeMb}MB.`);
  }
  if (size === 0) throw badRequest('Arquivo vazio.');
}

/** Salva o arquivo em UPLOAD_DIR/resumes e devolve o caminho. O nome é gerado pelo servidor. */
export async function saveFile(buffer: Buffer, userId: number, originalName: string): Promise<string> {
  const dir = join(config.uploadDir, RESUME_SUBDIR);
  await mkdir(dir, { recursive: true });

  const stamp = new Date().toISOString().replace(/[-:T]/g, '').slice(0, 14); // YYYYMMDDHHMMSS
  const filename = `resume_${userId}_${stamp}_${randomUUID().slice(0, 8)}${extname(originalName).toLowerCase()}`;
  const filePath = join(dir, filename);
  await writeFile(filePath, buffer);
  return filePath;
}

async function extractTextFromPdf(buffer: Buffer): Promise<string> {
  try {
    const pdf = await getDocumentProxy(new Uint8Array(buffer));
    const { text } = await extractPdfText(pdf, { mergePages: true });
    return text;
  } catch (err) {
    console.error('Erro ao ler PDF:', err);
    return '';
  }
}

async function extractTextFromDocx(buffer: Buffer): Promise<string> {
  try {
    const { value } = await mammoth.extractRawText({ buffer });
    return value;
  } catch (err) {
    console.error('Erro ao ler DOCX:', err);
    return '';
  }
}

/** Extrai o texto conforme a extensão. Falhas de leitura nunca derrubam o upload (retorna ""). */
export async function extractText(filename: string, buffer: Buffer): Promise<string> {
  const ext = extname(filename).toLowerCase();
  if (ext === '.pdf') return extractTextFromPdf(buffer);
  if (ext === '.docx' || ext === '.doc') return extractTextFromDocx(buffer);
  return '';
}
