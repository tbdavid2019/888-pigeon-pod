package top.asimov.pigeon.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.model.entity.SystemConfig;

/**
 * Generates dynamic, zero-secret SKILL.md and llms.txt documents so external AI agents
 * (such as Muse and OpenClaw) can discover PigeonPod's MCP endpoint and REST API using
 * only the service URL and user-supplied API Key.
 */
@Service
public class AgentDiscoveryService {

  private static final String FALLBACK_VERSION = "1.37.5";

  private final SystemConfigService systemConfigService;
  private final BuildProperties buildProperties;

  @Autowired
  public AgentDiscoveryService(SystemConfigService systemConfigService,
      @Autowired(required = false) BuildProperties buildProperties) {
    this.systemConfigService = systemConfigService;
    this.buildProperties = buildProperties;
  }

  public AgentDiscoveryService(SystemConfigService systemConfigService) {
    this(systemConfigService, null);
  }

  public String resolveBaseUrl(HttpServletRequest request) {
    SystemConfig config = systemConfigService != null ? systemConfigService.getCurrentConfig() : null;
    if (config != null && StringUtils.hasText(config.getBaseUrl())) {
      return trimTrailingSlash(config.getBaseUrl());
    }
    if (request == null) {
      return "https://your-pigeonpod-host";
    }
    String scheme = request.getScheme();
    String host = request.getServerName();
    int port = request.getServerPort();
    boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
        || ("https".equalsIgnoreCase(scheme) && port == 443)
        || port <= 0;
    return defaultPort ? scheme + "://" + host : scheme + "://" + host + ":" + port;
  }

  public String resolveVersion() {
    if (buildProperties != null && StringUtils.hasText(buildProperties.getVersion())) {
      return buildProperties.getVersion();
    }
    return FALLBACK_VERSION;
  }

  public String buildLlmsTxt(HttpServletRequest request) {
    String baseUrl = resolveBaseUrl(request);
    String version = resolveVersion();
    return """
        # PigeonPod
        
        > Self-hosted YouTube & BiliBili to Podcast RSS server (v%s).
        > Base URL: %s
        
        ## Agent Integration
        - [SKILL.md (Full Agent & OpenClaw Instructions)](%s/skill.md): Complete MCP tool reference, REST API schema, authentication headers, and step-by-step workflows.
        - [Streamable HTTP MCP Endpoint](%s/mcp): JSON-RPC 2.0 MCP server (2025-03-26 / 2024-11-05) authenticated via `Authorization: Bearer <API_KEY>` or `X-API-Key: <API_KEY>`.
        
        ## Authentication
        Provide your PigeonPod **Agent / MCP Token** (`pp_agent_...`, found in Settings -> Account -> AI Agent Integration) via:
        - `Authorization: Bearer <YOUR_AGENT_TOKEN>`
        - `X-API-Key: <YOUR_AGENT_TOKEN>`
        (Read-only RSS `?apikey=` keys are scoped to `/api/rss/**` only.)
        """.formatted(version, baseUrl, baseUrl, baseUrl);
  }

  public String buildSkillMarkdown(HttpServletRequest request) {
    String baseUrl = resolveBaseUrl(request);
    String version = resolveVersion();
    return """
        ---
        name: pigeonpod
        description: Manage PigeonPod YouTube & BiliBili podcast feeds, download filters, custom RSS bundles, public/API-key access policies, closed AI tags, and episodes on %s via MCP or HTTP REST.
        homepage: %s
        version: %s
        ---
        
        # PigeonPod Agent Skill (`%s`)
        
        You are interacting with a **PigeonPod v%s** instance at `%s`.
        Never hardcode or log real API keys in files or repositories. Always ask the user for or reference `<YOUR_API_KEY>` at runtime.
        
        ---
        
        ## 1. Authentication
        
        Obtain the user's dedicated **Agent / MCP Token** (`pp_agent_...`) from PigeonPod **Settings -> Account -> AI Agent Integration (MCP / SKILL.md)**.
        *(Note: Read-only RSS `?apikey=` keys are scoped exclusively to `/api/rss/**` feeds and cannot access `/mcp` or management APIs. Set `System Settings -> Base URL` when running behind TLS termination so discovery always publishes your canonical HTTPS URL.)*
        Pass the Agent Token on every `/mcp` and management `/api/**` request using HTTP headers:
        
        - `Authorization: Bearer <YOUR_API_KEY>` (recommended)
        - `X-API-Key: <YOUR_API_KEY>`
        
        ---
        
        ## 2. Option A: Connect via Streamable HTTP MCP (Recommended)
        
        - **MCP URL**: `%s/mcp`
        - **Protocol**: Model Context Protocol JSON-RPC 2.0 (`2025-03-26` & `2024-11-05`)
        - **Session Header**: `Mcp-Session-Id` returned by `initialize`
        
        Example client config (Muse / OpenClaw / Cursor / Claude Desktop):
        
        ```json
        {
          "mcpServers": {
            "pigeonpod": {
              "type": "http",
              "url": "%s/mcp",
              "headers": {
                "Authorization": "Bearer <YOUR_API_KEY>"
              }
            }
          }
        }
        ```
        
        ### Available MCP Tools
        
        | Tool | Purpose |
        | --- | --- |
        | `pigeon_status` | Dashboard episode counts (`PENDING`, `DOWNLOADING`, `COMPLETED`, `FAILED`) & instance config summary |
        | `pigeon_list_feeds` | List channels, playlists, and custom bundles (supports `kind`, `tagSlug`, `query` filters) |
        | `pigeon_get_feed` | Get full feed/bundle details + `subscribeInfo` (`publicUrl`, `privateUrl`, `accessMode`, `effectivePublic`) |
        | `pigeon_preview_feed` | Resolve a YouTube/BiliBili channel, playlist, or single-video URL/ID before subscribing |
        | `pigeon_add_feed` | Subscribe to a channel/playlist from `sourceUrl` with optional download/filter/access settings |
        | `pigeon_update_feed_config` | Partially update any channel, playlist, or `unified` feed setting without wiping unspecified fields |
        | `pigeon_set_feed_access_mode` | Switch RSS API Key policy (`PUBLIC`, `INHERIT`, `PRIVATE`) for a feed, `unified`, or `bundle` |
        | `pigeon_refresh_feed` | Immediately check and sync new episodes for a channel or playlist |
        | `pigeon_delete_feed` | Delete a channel, playlist, or bundle (requires `confirm: true`) |
        | `pigeon_list_episodes` | List episodes for a feed/bundle or filter queue episodes by status |
        | `pigeon_episode_action` | Run `download`, `retry`, `cancel`, or `delete` on an episode ID |
        | `pigeon_list_tags` | List predefined closed-vocabulary AI tags (`id`, `slug`, `name`, `description`) |
        | `pigeon_manage_bundle` | Create or update custom RSS aggregation bundles (auto rules, closed tags, manual includes/excludes) |
        | `pigeon_analyze_feed` | Run LLM closed-tag classification + summary on a feed, or set manual `tagIds` |
        
        ---
        
        ## 3. Option B: Direct HTTP REST API (`curl` / OpenClaw Shell)
        
        All endpoints below accept `Authorization: Bearer <YOUR_API_KEY>` or `X-API-Key: <YOUR_API_KEY>`.
        Standard responses wrap data as `{"code": 200, "msg": "ok", "data": ...}`.
        
        ### 3.1 List Feeds, Bundles, Tags & Queue Status
        
        ```bash
        # List all channels and playlists (includes tags, accessMode, autoDownloadEnabled, filters)
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/feed/list"
        
        # Get single feed detail + RSS subscribe URLs
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/feed/channel/detail/<FEED_ID>"
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/feed/channel/subscribe-info/<FEED_ID>"
        
        # List custom aggregation bundles
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/feed/bundle/list"
        
        # List predefined closed-vocabulary AI tags
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/ai/tags"
        
        # Dashboard download queue statistics
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/dashboard/statistics"
        ```
        
        ### 3.2 Add a New Subscription (Safe 2-Step Flow)
        
        1. **Fetch / resolve** the URL or ID (`youtube.com/@handle`, channel ID `UC...`, playlist URL/ID, or BiliBili space/collection):
        
        ```bash
        curl -s -X POST "%s/api/feed/fetch" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{"source": "https://www.youtube.com/@handle"}'
        ```
        
        2. Inspect `data.feed` (note `type`: `CHANNEL` -> `/api/feed/channel/add` or `PLAYLIST` -> `/api/feed/playlist/add`). Override any optional fields you want, then **Add**:
        
        ```bash
        curl -s -X POST "%s/api/feed/channel/add" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{
            "id": "<RESOLVED_FEED_ID>",
            "title": "<RESOLVED_TITLE>",
            "source": "YOUTUBE",
            "autoDownloadEnabled": true,
            "autoDownloadLimit": 3,
            "maximumEpisodes": 50,
            "downloadType": "AUDIO",
            "accessMode": "PUBLIC"
          }'
        ```
        
        ### 3.3 Adjust Feed Parameters Safely (`PATCH`)
        
        Use `PATCH /api/feed/{channel|playlist|unified}/config/{id}` to modify **only** the fields you pass (unspecified fields remain untouched):
        
        ```bash
        curl -s -X PATCH "%s/api/feed/channel/config/<FEED_ID>" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{
            "autoDownloadEnabled": true,
            "autoDownloadLimit": 5,
            "maximumEpisodes": 30,
            "excludeLiveVod": true,
            "minimumDuration": 180
          }'
        ```
        
        Common configurable fields:
        - `autoDownloadEnabled` (`boolean`): Auto-download new episodes.
        - `autoDownloadLimit` (`integer`): Max initial episodes on init/catch-up.
        - `autoDownloadDelayMinutes` (`integer`): Delay in minutes before auto-downloading newly discovered episodes.
        - `maximumEpisodes` (`integer | null`): Max downloaded episodes kept locally before old files are rotated out.
        - `downloadType` (`"AUDIO"` | `"VIDEO"`), `audioQuality` (`0`-`10`, lower is higher quality in yt-dlp or preset bitrate), `videoQuality` (`string`), `videoEncoding` (`string`).
        - `minimumDuration` (`integer`, seconds), `maximumDuration` (`integer`, minutes in UI / check detail schema).
        - `excludeLiveVod` (`boolean`), `onlyLiveVod` (`boolean`).
        - `titleContainKeywords`, `titleExcludeKeywords`, `descriptionContainKeywords`, `descriptionExcludeKeywords` (`string`, comma `,` for OR, plus `+` for AND).
        - `subtitleLanguages` (`string`, e.g. `"zh-TW,en"` or `"off"`), `subtitleFormat` (`"vtt"` | `"srt"`).
        - `customTitle` (`string`), `language` (`string`, RSS language code like `"zh-TW"`, `"en"`), `ytDlpArgs` (`string`).
        - `accessMode` (`"PUBLIC"` | `"INHERIT"` | `"PRIVATE"`): Controls whether the RSS XML URL requires `?apikey=...`.
        
        ### 3.4 Switch Public / API-Key RSS Policy
        
        ```bash
        # Channel / Playlist: {channel|playlist}, or use type="unified", id="all"
        curl -s -X POST "%s/api/feed/channel/public-link/<FEED_ID>" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{"accessMode": "PUBLIC"}'
        
        # Custom Bundle
        curl -s -X POST "%s/api/feed/bundle/access-mode/<BUNDLE_ID>" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{"accessMode": "PUBLIC"}'
        ```
        
        `accessMode` values:
        - `"PUBLIC"`: Public RSS link works without an API Key regardless of global setting.
        - `"INHERIT"`: Follows system-wide Public RSS toggle.
        - `"PRIVATE"`: Always requires a valid API Key.
        
        ### 3.5 Refresh Feeds & Manage Episodes
        
        ```bash
        curl -s -X POST -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/feed/channel/refresh/<FEED_ID>"
        curl -s -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/episode/list/<FEED_ID>?page=1&size=20"
        curl -s -X POST -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/episode/download/<EPISODE_ID>"
        curl -s -X POST -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/episode/retry/<EPISODE_ID>"
        curl -s -X POST -H "Authorization: Bearer <YOUR_API_KEY>" "%s/api/episode/cancel/<EPISODE_ID>"
        ```
        
        ### 3.6 Custom Aggregation Bundles & Closed AI Tags
        
        ```bash
        # Create a custom bundle matching closed AI tags
        curl -s -X POST "%s/api/feed/bundle" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{
            "title": "AI Podcasts",
            "slug": "ai-podcasts",
            "mode": "AUTO",
            "accessMode": "PUBLIC",
            "ruleTagIds": ["<TAG_ID>"],
            "ruleAutoDownloadOnly": false,
            "maxEpisodes": 100
          }'
        
        # Run LLM classification + summary on a feed
        curl -s -X POST "%s/api/ai/feeds/channel/<FEED_ID>/analyze" \\
          -H "Authorization: Bearer <YOUR_API_KEY>" \\
          -H "Content-Type: application/json" \\
          -d '{"generateTags": true, "generateSummary": true}'
        ```
        """.formatted(
        baseUrl, baseUrl, version, baseUrl, version, baseUrl,
        baseUrl, baseUrl,
        baseUrl, baseUrl, baseUrl, baseUrl, baseUrl, baseUrl,
        baseUrl, baseUrl,
        baseUrl,
        baseUrl, baseUrl,
        baseUrl, baseUrl, baseUrl, baseUrl, baseUrl,
        baseUrl, baseUrl);
  }

  private String trimTrailingSlash(String value) {
    String trimmed = value.trim();
    while (trimmed.endsWith("/")) {
      trimmed = trimmed.substring(0, trimmed.length() - 1);
    }
    return trimmed;
  }

  private String firstHeaderValue(String header) {
    if (!StringUtils.hasText(header)) {
      return null;
    }
    int commaIdx = header.indexOf(',');
    String first = commaIdx >= 0 ? header.substring(0, commaIdx) : header;
    return first.trim();
  }
}
