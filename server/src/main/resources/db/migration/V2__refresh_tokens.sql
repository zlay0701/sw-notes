-- V2 补充 refresh token 持久化：规格书要求 refresh 轮换与 logout 作废，
-- 无状态 JWT 本身无法作废，因此用一张轻量表记录哈希（不存明文 token）。
CREATE TABLE refresh_tokens (
  id          UUID PRIMARY KEY,
  user_id     BIGINT NOT NULL REFERENCES users(id),
  token_hash  VARCHAR(128) NOT NULL UNIQUE,
  expires_at  TIMESTAMPTZ NOT NULL,
  revoked     BOOLEAN NOT NULL DEFAULT FALSE,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id, revoked);
