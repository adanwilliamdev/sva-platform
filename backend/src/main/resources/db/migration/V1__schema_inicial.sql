-- Schema inicial (equivalente à migração Alembic 0001 da versão Python).
-- Enums ficam como VARCHAR + CHECK (sem tipo ENUM nativo, que complica migrações).

CREATE TABLE users (
    id              SERIAL       NOT NULL,
    email           VARCHAR(320) NOT NULL,
    username        VARCHAR(64)  NOT NULL,
    hashed_password VARCHAR(255) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    user_type       VARCHAR(20)  NOT NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT ck_users_user_type CHECK (user_type IN ('candidate', 'recruiter'))
);

CREATE TABLE jobs (
    id              SERIAL       NOT NULL,
    recruiter_id    INTEGER      NOT NULL,
    title           VARCHAR(255) NOT NULL,
    company         VARCHAR(255) NOT NULL,
    description     TEXT         NOT NULL,
    requirements    TEXT,
    skills_required TEXT,
    location        VARCHAR(255),
    salary_range    VARCHAR(255),
    is_active       BOOLEAN      NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_jobs PRIMARY KEY (id),
    CONSTRAINT fk_jobs_recruiter_id_users FOREIGN KEY (recruiter_id) REFERENCES users (id)
);
CREATE INDEX ix_jobs_is_active ON jobs (is_active);
CREATE INDEX ix_jobs_recruiter_id ON jobs (recruiter_id);

CREATE TABLE resumes (
    id          SERIAL       NOT NULL,
    user_id     INTEGER      NOT NULL,
    title       VARCHAR(255) NOT NULL,
    skills      TEXT,
    experience  TEXT,
    education   TEXT,
    raw_text    TEXT,
    file_url    VARCHAR(1024),
    file_name   VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ,
    CONSTRAINT pk_resumes PRIMARY KEY (id),
    CONSTRAINT fk_resumes_user_id_users FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX ix_resumes_user_id ON resumes (user_id);

CREATE TABLE applications (
    id                  SERIAL      NOT NULL,
    job_id              INTEGER     NOT NULL,
    candidate_id        INTEGER     NOT NULL,
    resume_id           INTEGER     NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'pending',
    compatibility_score DOUBLE PRECISION,
    applied_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_applications PRIMARY KEY (id),
    CONSTRAINT fk_applications_candidate_id_users FOREIGN KEY (candidate_id) REFERENCES users (id),
    CONSTRAINT fk_applications_job_id_jobs FOREIGN KEY (job_id) REFERENCES jobs (id),
    -- RESTRICT: apagar um currículo já usado em candidatura é bloqueado.
    CONSTRAINT fk_applications_resume_id_resumes FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE RESTRICT,
    -- Impede candidatura duplicada mesmo em requisições concorrentes.
    CONSTRAINT uq_applications_job_candidate UNIQUE (job_id, candidate_id),
    CONSTRAINT ck_applications_application_status CHECK (status IN ('pending', 'reviewed', 'accepted', 'rejected'))
);
CREATE INDEX ix_applications_candidate_id ON applications (candidate_id);
CREATE INDEX ix_applications_resume_id ON applications (resume_id);

CREATE TABLE conversations (
    id            SERIAL      NOT NULL,
    job_id        INTEGER     NOT NULL,
    candidate_id  INTEGER     NOT NULL,
    recruiter_id  INTEGER     NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ,
    CONSTRAINT pk_conversations PRIMARY KEY (id),
    CONSTRAINT fk_conversations_candidate_id_users FOREIGN KEY (candidate_id) REFERENCES users (id),
    CONSTRAINT fk_conversations_job_id_jobs FOREIGN KEY (job_id) REFERENCES jobs (id),
    CONSTRAINT fk_conversations_recruiter_id_users FOREIGN KEY (recruiter_id) REFERENCES users (id),
    -- Uma conversa por combinação de vaga, candidato e recrutador.
    CONSTRAINT uq_conversations_participants UNIQUE (job_id, candidate_id, recruiter_id)
);
CREATE INDEX ix_conversations_candidate_id ON conversations (candidate_id);
CREATE INDEX ix_conversations_recruiter_id ON conversations (recruiter_id);

CREATE TABLE interviews (
    id             SERIAL       NOT NULL,
    application_id INTEGER      NOT NULL,
    job_id         INTEGER      NOT NULL,
    candidate_id   INTEGER      NOT NULL,
    recruiter_id   INTEGER      NOT NULL,
    scheduled_at   TIMESTAMPTZ  NOT NULL,
    location       VARCHAR(500),
    notes          TEXT,
    status         VARCHAR(20)  NOT NULL DEFAULT 'scheduled',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_interviews PRIMARY KEY (id),
    CONSTRAINT fk_interviews_application_id_applications FOREIGN KEY (application_id) REFERENCES applications (id),
    CONSTRAINT fk_interviews_candidate_id_users FOREIGN KEY (candidate_id) REFERENCES users (id),
    CONSTRAINT fk_interviews_job_id_jobs FOREIGN KEY (job_id) REFERENCES jobs (id),
    CONSTRAINT fk_interviews_recruiter_id_users FOREIGN KEY (recruiter_id) REFERENCES users (id),
    CONSTRAINT ck_interviews_interview_status CHECK (status IN ('scheduled', 'completed', 'cancelled'))
);
CREATE INDEX ix_interviews_application_id ON interviews (application_id);
CREATE INDEX ix_interviews_candidate_id ON interviews (candidate_id);
CREATE INDEX ix_interviews_recruiter_id ON interviews (recruiter_id);

CREATE TABLE messages (
    id              SERIAL      NOT NULL,
    conversation_id INTEGER     NOT NULL,
    sender_id       INTEGER     NOT NULL,
    message         TEXT        NOT NULL,
    is_read         BOOLEAN     NOT NULL DEFAULT false,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_messages PRIMARY KEY (id),
    CONSTRAINT fk_messages_conversation_id_conversations FOREIGN KEY (conversation_id) REFERENCES conversations (id),
    CONSTRAINT fk_messages_sender_id_users FOREIGN KEY (sender_id) REFERENCES users (id)
);
CREATE INDEX ix_messages_conversation_created ON messages (conversation_id, created_at);
