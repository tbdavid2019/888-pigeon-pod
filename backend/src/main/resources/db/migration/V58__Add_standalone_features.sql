-- Standalone v1.32.0 features: public RSS links, podcast description footer, yt-dlp auto-update, passkeys, Pocket Casts

ALTER TABLE system_config ADD COLUMN public_rss_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN unified_feed_public INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN podcast_footer_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN podcast_footer_text TEXT NULL;
ALTER TABLE system_config ADD COLUMN podcast_footer_apply_channel INTEGER NOT NULL DEFAULT 1;
ALTER TABLE system_config ADD COLUMN podcast_footer_apply_episode INTEGER NOT NULL DEFAULT 1;
ALTER TABLE system_config ADD COLUMN yt_dlp_auto_update_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE system_config ADD COLUMN yt_dlp_auto_update_channel TEXT NOT NULL DEFAULT 'stable';
ALTER TABLE system_config ADD COLUMN yt_dlp_auto_update_interval_hours INTEGER NOT NULL DEFAULT 24;
ALTER TABLE system_config ADD COLUMN yt_dlp_last_checked_at TIMESTAMP NULL;
ALTER TABLE system_config ADD COLUMN yt_dlp_latest_version TEXT NULL;

ALTER TABLE channel ADD COLUMN public_link_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE playlist ADD COLUMN public_link_enabled INTEGER NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS user_passkey (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    credential_id TEXT NOT NULL UNIQUE,
    public_key_cose TEXT NOT NULL,
    aaguid TEXT NULL,
    sign_count INTEGER NOT NULL DEFAULT 0,
    transports TEXT NULL,
    label TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    last_used_at TIMESTAMP NULL
);

CREATE INDEX IF NOT EXISTS idx_user_passkey_user_id ON user_passkey(user_id);

CREATE TABLE IF NOT EXISTS user_pocketcasts (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL UNIQUE,
    email TEXT NOT NULL,
    token TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
