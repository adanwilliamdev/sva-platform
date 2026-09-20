import { rm } from 'node:fs/promises';
import { Router } from 'express';
import multer from 'multer';
import { z } from 'zod';
import { config } from '../config.js';
import type { Db } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth, requireRole } from '../middleware/auth.js';
import { extractText, saveFile, validateFile } from '../services/fileProcessor.js';
import { HttpError, forbidden, notFound, parse } from '../utils/errors.js';
import { intParam } from '../utils/http.js';
import { serializeResume } from '../utils/serializers.js';

const resumeSchema = z.object({
  title: z.string().trim().min(1),
  skills: z.string().optional(),
  experience: z.string().optional(),
  education: z.string().optional(),
});

/** Sem arquivo enviado: usa as skills como texto base do currículo (lista JSON ou texto livre). */
function textFromSkills(skills: string): string {
  try {
    const parsed: unknown = JSON.parse(skills);
    if (Array.isArray(parsed)) return parsed.map(String).join(' ');
  } catch {
    /* não é JSON: usa o texto como veio */
  }
  return skills;
}

export function resumesRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);
  const upload = multer({
    storage: multer.memoryStorage(),
    limits: { fileSize: config.maxUploadSizeMb * 1024 * 1024, files: 1 },
  });

  router.post(
    '/',
    auth,
    requireRole('candidate', 'Only candidates can create resumes'),
    upload.single('file'),
    async (req, res) => {
      const user = currentUser(req);
      const data = parse(resumeSchema, req.body ?? {});

      let rawText = '';
      let fileUrl: string | null = null;
      let fileName: string | null = null;

      const file = req.file;
      if (file) {
        validateFile(file.originalname, file.size);
        fileUrl = await saveFile(file.buffer, user.id, file.originalname);
        fileName = file.originalname;
        rawText = await extractText(file.originalname, file.buffer);
      }

      if (!rawText && data.skills) rawText = textFromSkills(data.skills);

      const resume = await db
        .insertInto('resumes')
        .values({
          user_id: user.id,
          title: data.title,
          skills: data.skills ?? null,
          experience: data.experience ?? null,
          education: data.education ?? null,
          raw_text: rawText,
          file_url: fileUrl,
          file_name: fileName,
          created_at: nowIso(),
          updated_at: null,
        })
        .returningAll()
        .executeTakeFirstOrThrow();

      res.json(serializeResume(resume));
    },
  );

  router.get('/', auth, async (req, res) => {
    const resumes = await db
      .selectFrom('resumes')
      .selectAll()
      .where('user_id', '=', currentUser(req).id)
      .orderBy('id')
      .execute();
    res.json(resumes.map(serializeResume));
  });

  router.get('/:id', auth, async (req, res) => {
    const user = currentUser(req);
    const resumeId = intParam(req.params.id, 'resume_id');

    const resume = await db.selectFrom('resumes').selectAll().where('id', '=', resumeId).executeTakeFirst();
    if (!resume) throw notFound('Resume not found');

    if (user.user_type === 'recruiter') {
      // Recrutador só vê currículos de candidatos que se candidataram a uma vaga dele.
      const application = await db
        .selectFrom('applications')
        .innerJoin('jobs', 'jobs.id', 'applications.job_id')
        .select('applications.id')
        .where('applications.resume_id', '=', resumeId)
        .where('jobs.recruiter_id', '=', user.id)
        .executeTakeFirst();
      if (!application) throw forbidden();
    } else if (resume.user_id !== user.id) {
      throw forbidden();
    }

    res.json(serializeResume(resume));
  });

  router.delete('/:id', auth, async (req, res) => {
    const user = currentUser(req);
    const resumeId = intParam(req.params.id, 'resume_id');

    const resume = await db.selectFrom('resumes').selectAll().where('id', '=', resumeId).executeTakeFirst();
    if (!resume) throw notFound('Resume not found');
    if (resume.user_id !== user.id) throw forbidden();

    const inUse = await db.selectFrom('applications').select('id').where('resume_id', '=', resumeId).executeTakeFirst();
    if (inUse) {
      throw new HttpError(409, 'Este currículo está vinculado a candidaturas e não pode ser excluído.');
    }

    await db.deleteFrom('resumes').where('id', '=', resumeId).execute();
    if (resume.file_url) await rm(resume.file_url, { force: true });

    res.json({ message: 'Resume deleted successfully' });
  });

  return router;
}
