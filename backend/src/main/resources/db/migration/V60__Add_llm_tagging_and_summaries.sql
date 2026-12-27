-- LLM provider settings, closed-vocabulary feed tag taxonomy, feed/episode AI summaries, and bundle tag rules

ALTER TABLE system_config ADD COLUMN llm_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN llm_base_url TEXT NULL;
ALTER TABLE system_config ADD COLUMN llm_api_key TEXT NULL;
ALTER TABLE system_config ADD COLUMN llm_model TEXT NULL;
ALTER TABLE system_config ADD COLUMN llm_auto_tag_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN llm_auto_summary_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN llm_max_tags_per_feed INTEGER NOT NULL DEFAULT 3;

ALTER TABLE channel ADD COLUMN ai_summary TEXT NULL;
ALTER TABLE channel ADD COLUMN ai_tagged_at TIMESTAMP NULL;

ALTER TABLE playlist ADD COLUMN ai_summary TEXT NULL;
ALTER TABLE playlist ADD COLUMN ai_tagged_at TIMESTAMP NULL;

ALTER TABLE episode ADD COLUMN ai_summary TEXT NULL;

ALTER TABLE feed_bundle ADD COLUMN rule_tag_ids TEXT NULL;

CREATE TABLE IF NOT EXISTS feed_tag (
    id TEXT PRIMARY KEY,
    slug TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    description TEXT NULL,
    color TEXT NOT NULL DEFAULT 'indigo',
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feed_tag_slug ON feed_tag(slug);

CREATE TABLE IF NOT EXISTS feed_tag_mapping (
    id TEXT PRIMARY KEY,
    feed_type TEXT NOT NULL,
    feed_id TEXT NOT NULL,
    tag_id TEXT NOT NULL,
    source TEXT NOT NULL DEFAULT 'MANUAL',
    created_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_feed_tag_mapping_unique
    ON feed_tag_mapping(feed_type, feed_id, tag_id);
CREATE INDEX IF NOT EXISTS idx_feed_tag_mapping_tag
    ON feed_tag_mapping(tag_id);

-- Pre-defined closed-set initial tag taxonomy (users can add, edit, or delete anytime)
INSERT OR IGNORE INTO feed_tag (id, slug, name, description, color, created_at, updated_at) VALUES
  ('tag-ai-tech', 'ai-tech', 'AI 與科技', 'Artificial Intelligence, LLMs, tech industry trends, semiconductors, and consumer tech.', 'indigo', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-software', 'software', '軟體開發', 'Software engineering, programming languages, DevOps, architecture, and open-source tools.', 'cyan', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-finance', 'finance', '財經投資', 'Macroeconomics, stock markets, personal finance, investing, and business strategy.', 'teal', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-news', 'news', '時事新聞', 'Current events, geopolitics, public policy, and social commentary.', 'orange', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-english', 'english', '語言學習', 'English listening practice, language tutorials, vocabulary, and pronunciation.', 'blue', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-science', 'science', '科學知識', 'Physics, biology, medicine, psychology, space, and evidence-based explainers.', 'grape', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-career', 'career', '創業職場', 'Startups, founder interviews, productivity, leadership, and career growth.', 'violet', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  ('tag-culture', 'culture', '人文生活', 'History, philosophy, literature, music, film, and lifestyle conversations.', 'pink', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
