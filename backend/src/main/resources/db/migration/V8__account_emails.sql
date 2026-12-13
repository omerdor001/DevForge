-- Milestone 8: email verification and password reset.

ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ;

-- Single-use tokens sent by email. Only a SHA-256 hash of each token is stored, so a database leak
-- does not reveal usable links.
CREATE TABLE account_tokens (
    id         UUID         PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose    VARCHAR(20)  NOT NULL,
    token_hash VARCHAR(64)  NOT NULL,
    expires_at TIMESTAMPTZ  NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_account_tokens_hash UNIQUE (token_hash),
    CONSTRAINT ck_account_tokens_purpose CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD'))
);

CREATE INDEX ix_account_tokens_user_purpose ON account_tokens (user_id, purpose);
