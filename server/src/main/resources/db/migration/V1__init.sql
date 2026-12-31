-- V1 初始表结构，与规格书第 5 节一致。
-- 全文搜索使用 PostgreSQL pg_trgm 扩展 + GIN 索引 + ILIKE，不引入 Elasticsearch。
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE users (
  id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  username        VARCHAR(64) UNIQUE,          -- 微信首登用户可为空，补设后填
  password_hash   VARCHAR(255),                -- BCrypt；微信首登可为空
  wechat_openid   VARCHAR(128) UNIQUE,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE folders (
  id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id    BIGINT NOT NULL REFERENCES users(id),
  name       VARCHAR(64) NOT NULL,
  sort       INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (user_id, name)
);

CREATE TABLE notes (
  id          UUID PRIMARY KEY,
  user_id     BIGINT NOT NULL REFERENCES users(id),
  folder_id   BIGINT REFERENCES folders(id),   -- NULL = 未分类
  title       VARCHAR(200) NOT NULL DEFAULT '',
  content_md  TEXT NOT NULL DEFAULT '',
  pinned      BOOLEAN NOT NULL DEFAULT FALSE,
  favorite    BOOLEAN NOT NULL DEFAULT FALSE,
  version     INT NOT NULL DEFAULT 1,          -- 乐观锁
  deleted_at  TIMESTAMPTZ,                     -- 非空 = 在回收站
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE attachments (
  id           UUID PRIMARY KEY,
  user_id      BIGINT NOT NULL REFERENCES users(id),
  note_id      UUID,                           -- 首次插入的笔记，可空
  storage_key  VARCHAR(512) NOT NULL,          -- R2 对象路径，如 users/1/2026/12/<uuid>.jpg
  mime         VARCHAR(64) NOT NULL,
  size_bytes   BIGINT NOT NULL,
  width        INT,
  height       INT,
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notes_user_list  ON notes (user_id, deleted_at, pinned DESC, updated_at DESC);
CREATE INDEX idx_notes_user_folder ON notes (user_id, folder_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_notes_title_trgm   ON notes USING GIN (title gin_trgm_ops);
CREATE INDEX idx_notes_content_trgm ON notes USING GIN (content_md gin_trgm_ops);
CREATE INDEX idx_attachments_user ON attachments (user_id);
