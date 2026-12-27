-- Add custom feed bundles (aggregation feeds) and per-feed/per-bundle API key access policy

CREATE TABLE IF NOT EXISTS feed_bundle (
    id TEXT PRIMARY KEY,
    slug TEXT NULL UNIQUE,
    title TEXT NOT NULL,
    description TEXT NULL,
    language TEXT NULL,
    custom_cover_ext TEXT NULL,
    mode TEXT NOT NULL DEFAULT 'AUTO',
    rule_sources TEXT NULL,
    rule_feed_types TEXT NULL,
    rule_download_types TEXT NULL,
    rule_languages TEXT NULL,
    rule_title_include TEXT NULL,
    rule_title_exclude TEXT NULL,
    rule_auto_download_only INTEGER NOT NULL DEFAULT 0,
    include_feed_keys TEXT NULL,
    exclude_feed_keys TEXT NULL,
    max_episodes INTEGER NOT NULL DEFAULT 300,
    access_mode TEXT NOT NULL DEFAULT 'INHERIT',
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feed_bundle_slug ON feed_bundle(slug);

ALTER TABLE channel ADD COLUMN access_mode TEXT NOT NULL DEFAULT 'INHERIT';
ALTER TABLE playlist ADD COLUMN access_mode TEXT NOT NULL DEFAULT 'INHERIT';
ALTER TABLE system_config ADD COLUMN unified_feed_access_mode TEXT NOT NULL DEFAULT 'INHERIT';

UPDATE channel SET access_mode = 'PUBLIC' WHERE public_link_enabled = 1;
UPDATE playlist SET access_mode = 'PUBLIC' WHERE public_link_enabled = 1;
UPDATE system_config SET unified_feed_access_mode = 'PUBLIC' WHERE unified_feed_public = 1;
