-- Separate dedicated Agent / MCP API token from read-only RSS link ?apikey= tokens

ALTER TABLE user ADD COLUMN agent_api_key TEXT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_user_agent_api_key ON user(agent_api_key);
