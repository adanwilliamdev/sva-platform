import { pathToFileURL } from 'node:url';
import { createDb, migrate, nowIso, type DbHandle } from './db.js';
import { hashPassword } from './utils/security.js';

/** Popula o banco com usuários e vagas de demonstração (só se ainda não houver o usuário demo). */
export async function seedDatabase({ db }: DbHandle): Promise<void> {
  console.log('🚀 Iniciando população do banco de dados...');

  const existing = await db.selectFrom('users').select('id').where('username', '=', 'recrutador').executeTakeFirst();
  if (existing) {
    console.log('⚠️ Banco já populado. Pulando seed...');
    return;
  }

  await db.transaction().execute(async (trx) => {
    const passwordHash = await hashPassword('123456');

    const recruiter = await trx
      .insertInto('users')
      .values({
        username: 'recrutador',
        email: 'recrutador@teste.com',
        full_name: 'Recrutador Teste',
        hashed_password: passwordHash,
        user_type: 'recruiter',
        is_active: 1,
        created_at: nowIso(),
      })
      .returning('id')
      .executeTakeFirstOrThrow();

    const candidate = await trx
      .insertInto('users')
      .values({
        username: 'adan',
        email: 'adan@teste.com',
        full_name: 'Adan William',
        hashed_password: passwordHash,
        user_type: 'candidate',
        is_active: 1,
        created_at: nowIso(),
      })
      .returning('id')
      .executeTakeFirstOrThrow();
    console.log('✅ Usuários criados');

    const candidateSkills = ['Java', 'Spring Boot', 'React', 'SQL', 'JavaScript', 'Docker', 'AWS'];
    const resume = await trx
      .insertInto('resumes')
      .values({
        user_id: candidate.id,
        title: 'Desenvolvedor Java',
        skills: JSON.stringify(candidateSkills),
        experience: JSON.stringify(['Empresa XPTO - Desenvolvedor Java (2022-2024)']),
        education: JSON.stringify(['Universidade Federal - Bacharelado em Computação']),
        raw_text: 'Experiência com desenvolvimento de aplicações web usando Java, Spring Boot, React, SQL e banco de dados.',
        file_url: null,
        file_name: null,
        created_at: nowIso(),
        updated_at: null,
      })
      .returning('id')
      .executeTakeFirstOrThrow();
    console.log('✅ Currículo criado');

    const jobs = [
      {
        title: 'Desenvolvedor Java Full Stack',
        company: 'TechNova Solutions',
        description: 'Vaga para desenvolvedor Java com Spring Boot e React',
        skills_required: ['Java', 'Spring Boot', 'React', 'SQL'],
        requirements: ['Experiência com Java 8+', 'Conhecimento em Spring Boot'],
        location: 'Remoto',
        salary_range: 'R$ 8.000 - R$ 12.000',
      },
      {
        title: 'Desenvolvedor Python Pleno',
        company: 'DataLab',
        description: 'Vaga para desenvolvedor Python com Django',
        skills_required: ['Python', 'Django', 'PostgreSQL'],
        requirements: ['Experiência com Django', 'Conhecimento em PostgreSQL'],
        location: 'São Paulo',
        salary_range: 'R$ 7.000 - R$ 10.000',
      },
      {
        title: 'Analista de Dados',
        company: 'DataCorp',
        description: 'Vaga para analista de dados com SQL e Python',
        skills_required: ['SQL', 'Python', 'Power BI'],
        requirements: ['Experiência com SQL', 'Conhecimento em Power BI'],
        location: 'Remoto',
        salary_range: 'R$ 6.000 - R$ 9.000',
      },
    ];

    console.log('💼 Criando vagas e candidaturas...');
    const mine = new Set(candidateSkills.map((s) => s.toLowerCase()));
    for (const job of jobs) {
      const inserted = await trx
        .insertInto('jobs')
        .values({
          recruiter_id: recruiter.id,
          title: job.title,
          company: job.company,
          description: job.description,
          skills_required: JSON.stringify(job.skills_required),
          requirements: JSON.stringify(job.requirements),
          location: job.location,
          salary_range: job.salary_range,
          is_active: 1,
          created_at: nowIso(),
        })
        .returning('id')
        .executeTakeFirstOrThrow();

      // Score simplificado para a demo (interseção de skills), igual ao seed original
      const required = new Set(job.skills_required.map((s) => s.toLowerCase()));
      const common = [...required].filter((s) => mine.has(s)).length;
      const score = Math.trunc((common / required.size) * 100);

      await trx
        .insertInto('applications')
        .values({
          job_id: inserted.id,
          resume_id: resume.id,
          candidate_id: candidate.id,
          compatibility_score: score,
          status: 'pending',
          applied_at: nowIso(),
        })
        .execute();
      console.log(`  ✅ ${job.title}: ${score}%`);
    }
  });

  console.log('\n🎉 Banco populado com dados de teste!');
  console.log('\n📋 Credenciais:');
  console.log('   👔 Recrutador: recrutador / 123456');
  console.log('   👨‍💼 Candidato: adan / 123456');
}

// `npm run seed` executa o arquivo diretamente
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const handle = createDb();
  await migrate(handle);
  await seedDatabase(handle);
  await handle.db.destroy();
}
