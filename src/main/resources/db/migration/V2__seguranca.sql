-- Verificação de e-mail, aprovação de recrutadores e anonimização de contas.
ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN approved_at TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN deleted_at TIMESTAMPTZ;

-- Contas que já existiam continuam funcionando.
UPDATE users SET email_verified_at = now(), approved_at = now();

CREATE TABLE email_verifications (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL);
CREATE INDEX ix_email_verifications_user_id ON email_verifications (user_id);
CREATE INDEX ix_messages_conversation_id_id ON messages (conversation_id, id);
