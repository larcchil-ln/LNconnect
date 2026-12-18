CREATE TABLE IF NOT EXISTS ln_ai_conversations (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  title TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ln_ai_conversations_user_updated
  ON ln_ai_conversations(user_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS ln_ai_messages (
  id TEXT PRIMARY KEY,
  conversation_id TEXT NOT NULL,
  user_id TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('user', 'assistant')),
  content TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  FOREIGN KEY (conversation_id) REFERENCES ln_ai_conversations(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_ln_ai_messages_conversation_created
  ON ln_ai_messages(conversation_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_ln_ai_messages_user
  ON ln_ai_messages(user_id, created_at DESC);
