package top.asimov.pigeon.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.model.entity.Episode;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.EpisodeStatus;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.model.enums.RssAccessMode;
import top.asimov.pigeon.model.response.FeedPack;

/**
 * Built-in MCP (Model Context Protocol) JSON-RPC 2.0 server supporting Streamable HTTP
 * (2025-03-26 & 2024-11-05) so external agents (Muse, OpenClaw, Cursor, etc.) can inspect,
 * subscribe, configure, and manage PigeonPod using an API Key.
 */
@Slf4j
@Service
public class McpService {

  private static final String DEFAULT_PROTOCOL_VERSION = "2025-03-26";
  private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS = Set.of(
      "2025-03-26", "2024-11-05", "2025-06-18");

  private final FeedService feedService;
  private final FeedBundleService feedBundleService;
  private final EpisodeService episodeService;
  private final DashboardService dashboardService;
  private final SystemConfigService systemConfigService;
  private final FeedTagService feedTagService;
  private final LlmService llmService;
  private final AgentDiscoveryService agentDiscoveryService;
  private final ObjectMapper objectMapper;

  public McpService(
      FeedService feedService,
      FeedBundleService feedBundleService,
      EpisodeService episodeService,
      DashboardService dashboardService,
      SystemConfigService systemConfigService,
      FeedTagService feedTagService,
      LlmService llmService,
      AgentDiscoveryService agentDiscoveryService,
      ObjectMapper objectMapper) {
    this.feedService = feedService;
    this.feedBundleService = feedBundleService;
    this.episodeService = episodeService;
    this.dashboardService = dashboardService;
    this.systemConfigService = systemConfigService;
    this.feedTagService = feedTagService;
    this.llmService = llmService;
    this.agentDiscoveryService = agentDiscoveryService;
    this.objectMapper = objectMapper;
  }

  public Map<String, Object> buildInitializeResult(Map<String, Object> params) {
    String requestedVersion = params != null && params.get("protocolVersion") instanceof String s
        ? s.trim()
        : DEFAULT_PROTOCOL_VERSION;
    String negotiated = SUPPORTED_PROTOCOL_VERSIONS.contains(requestedVersion)
        ? requestedVersion
        : DEFAULT_PROTOCOL_VERSION;

    Map<String, Object> capabilities = new LinkedHashMap<>();
    capabilities.put("tools", Map.of("listChanged", false));
    capabilities.put("resources", Map.of("subscribe", false, "listChanged", false));
    capabilities.put("prompts", Map.of("listChanged", false));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("protocolVersion", negotiated);
    result.put("capabilities", capabilities);
    result.put("serverInfo", Map.of(
        "name", "pigeonpod-mcp",
        "version", agentDiscoveryService.resolveVersion()));
    return result;
  }

  public List<Map<String, Object>> listTools() {
    List<Map<String, Object>> tools = new ArrayList<>();

    tools.add(toolDef(
        "pigeon_status",
        "Get PigeonPod queue statistics (pending/downloading/completed/failed counts), global public RSS status, LLM readiness, and tag count.",
        schema(Map.of(), List.of())));

    tools.add(toolDef(
        "pigeon_list_feeds",
        "List subscribed channels, playlists, and custom aggregation bundles, optionally filtered by kind, tagSlug, or search query.",
        schema(Map.of(
            "kind", prop("string", "Optional filter: all | feeds | channel | playlist | bundle"),
            "tagSlug", prop("string", "Optional closed tag slug or ID to filter feeds"),
            "query", prop("string", "Optional case-insensitive title/description filter")),
            List.of())));

    tools.add(toolDef(
        "pigeon_get_feed",
        "Get full configuration and RSS subscribe URLs (publicUrl, privateUrl, accessMode, effectivePublic) for a channel, playlist, unified feed, or bundle.",
        schema(Map.of(
            "type", prop("string", "Feed type: channel | playlist | unified | bundle"),
            "id", prop("string", "Feed or bundle ID (use 'all' for unified)")),
            List.of("type", "id"))));

    tools.add(toolDef(
        "pigeon_preview_feed",
        "Resolve and preview a YouTube or BiliBili channel, playlist, or single-video URL/ID without subscribing yet.",
        schema(Map.of(
            "sourceUrl", prop("string", "YouTube/BiliBili channel, @handle, playlist URL/ID, or video URL")),
            List.of("sourceUrl"))));

    tools.add(toolDef(
        "pigeon_add_feed",
        "Resolve a YouTube/BiliBili URL or ID and subscribe to it with optional automation, quality, filter, and RSS access overrides. Requires admin role.",
        schema(Map.ofEntries(
            Map.entry("sourceUrl", prop("string", "YouTube/BiliBili channel, @handle, playlist URL/ID, or video URL")),
            Map.entry("autoDownloadEnabled", prop("boolean", "Whether new episodes auto-download (optional)")),
            Map.entry("autoDownloadLimit", prop("integer", "Initial episodes to download on subscribe (optional)")),
            Map.entry("autoDownloadDelayMinutes", prop("integer", "Delay minutes before auto-downloading (optional)")),
            Map.entry("maximumEpisodes", prop("integer", "Max local episodes kept per feed (optional)")),
            Map.entry("downloadType", prop("string", "AUDIO or VIDEO (optional)")),
            Map.entry("audioQuality", prop("integer", "yt-dlp audio quality 0-10 (optional)")),
            Map.entry("videoQuality", prop("string", "Video quality constraint (optional)")),
            Map.entry("excludeLiveVod", prop("boolean", "Exclude archived livestreams (optional)")),
            Map.entry("onlyLiveVod", prop("boolean", "Only include archived livestreams (optional)")),
            Map.entry("minimumDuration", prop("integer", "Minimum duration in seconds (optional)")),
            Map.entry("maximumDuration", prop("integer", "Maximum duration in minutes (optional)")),
            Map.entry("titleContainKeywords", prop("string", "Title include filter keywords (optional)")),
            Map.entry("titleExcludeKeywords", prop("string", "Title exclude filter keywords (optional)")),
            Map.entry("customTitle", prop("string", "Override podcast display title (optional)")),
            Map.entry("language", prop("string", "RSS <language> code such as zh-TW or en (optional)")),
            Map.entry("accessMode", prop("string", "PUBLIC | INHERIT | PRIVATE (optional)"))),
            List.of("sourceUrl"))));

    tools.add(toolDef(
        "pigeon_update_feed_config",
        "Partially update configuration fields on an existing channel, playlist, or unified feed without resetting unspecified fields. Requires admin role.",
        schema(Map.of(
            "type", prop("string", "Feed type: channel | playlist | unified"),
            "id", prop("string", "Feed ID (use 'all' for unified)"),
            "config", prop("object", "Partial map of Feed fields to update (e.g. autoDownloadEnabled, maximumEpisodes, excludeLiveVod, minimumDuration, titleContainKeywords, downloadType, accessMode, customTitle, language)")),
            List.of("type", "id", "config"))));

    tools.add(toolDef(
        "pigeon_set_feed_access_mode",
        "Configure whether a feed, unified feed, or custom bundle allows public RSS without API Key. Requires admin role.",
        schema(Map.of(
            "type", prop("string", "Target type: channel | playlist | unified | bundle"),
            "id", prop("string", "Target ID (use 'all' for unified)"),
            "accessMode", prop("string", "PUBLIC (no API key), INHERIT (follow global setting), or PRIVATE (always require API key)")),
            List.of("type", "id", "accessMode"))));

    tools.add(toolDef(
        "pigeon_refresh_feed",
        "Trigger immediate remote sync/refresh for a channel or playlist. Requires admin role.",
        schema(Map.of(
            "type", prop("string", "Feed type: channel | playlist"),
            "id", prop("string", "Channel or playlist ID")),
            List.of("type", "id"))));

    tools.add(toolDef(
        "pigeon_delete_feed",
        "Permanently delete a channel, playlist, or custom bundle. Requires confirm=true and admin role.",
        schema(Map.of(
            "type", prop("string", "Target type: channel | playlist | bundle"),
            "id", prop("string", "Feed or bundle ID"),
            "confirm", prop("boolean", "Must be true to confirm deletion")),
            List.of("type", "id", "confirm"))));

    tools.add(toolDef(
        "pigeon_list_episodes",
        "List episodes belonging to a feed/bundle OR list episodes by download queue status (READY/PENDING/DOWNLOADING/COMPLETED/FAILED).",
        schema(Map.of(
            "feedId", prop("string", "Feed ID (or bundle ID when isBundle=true)"),
            "isBundle", prop("boolean", "Set true when feedId is a bundle ID"),
            "status", prop("string", "Queue status filter if feedId omitted: READY | PENDING | DOWNLOADING | COMPLETED | FAILED"),
            "search", prop("string", "Optional title search"),
            "page", prop("integer", "1-based page number (default 1)"),
            "size", prop("integer", "Page size up to 100 (default 20)")),
            List.of())));

    tools.add(toolDef(
        "pigeon_episode_action",
        "Perform download, retry, cancel, or delete on an episode ID. Requires admin role.",
        schema(Map.of(
            "action", prop("string", "download | retry | cancel | delete"),
            "episodeId", prop("string", "Episode ID")),
            List.of("action", "episodeId"))));

    tools.add(toolDef(
        "pigeon_list_tags",
        "List predefined closed-vocabulary AI tags configured in PigeonPod.",
        schema(Map.of(), List.of())));

    tools.add(toolDef(
        "pigeon_manage_bundle",
        "Create or update a custom aggregation feed bundle (AUTO, MANUAL, or HYBRID) with optional tag rules and RSS access mode. Requires admin role.",
        schema(Map.ofEntries(
            Map.entry("action", prop("string", "create | update")),
            Map.entry("id", prop("string", "Required when action=update")),
            Map.entry("title", prop("string", "Bundle title (required on create)")),
            Map.entry("slug", prop("string", "Optional URL slug for /api/rss/bundle/{slug}.xml")),
            Map.entry("description", prop("string", "Optional RSS description")),
            Map.entry("mode", prop("string", "AUTO | MANUAL | HYBRID")),
            Map.entry("accessMode", prop("string", "PUBLIC | INHERIT | PRIVATE")),
            Map.entry("maxEpisodes", prop("integer", "Max episodes in RSS feed")),
            Map.entry("ruleTagIds", prop("array", "List of closed tag IDs to match")),
            Map.entry("ruleSources", prop("string", "Comma-separated sources e.g. YOUTUBE,BILIBILI")),
            Map.entry("ruleFeedTypes", prop("string", "Comma-separated types e.g. CHANNEL,PLAYLIST")),
            Map.entry("ruleTitleInclude", prop("string", "Include keywords")),
            Map.entry("ruleTitleExclude", prop("string", "Exclude keywords")),
            Map.entry("ruleAutoDownloadOnly", prop("boolean", "Only include auto-download-enabled feeds")),
            Map.entry("includeFeedKeys", prop("string", "Comma-separated CHANNEL:id or PLAYLIST:id keys")),
            Map.entry("excludeFeedKeys", prop("string", "Comma-separated CHANNEL:id or PLAYLIST:id keys"))),
            List.of("action"))));

    tools.add(toolDef(
        "pigeon_analyze_feed",
        "Run LLM closed-tag classification and/or summary generation on a feed, OR manually assign closed tagIds. Requires admin role.",
        schema(Map.of(
            "type", prop("string", "channel | playlist"),
            "id", prop("string", "Feed ID"),
            "tagIds", prop("array", "Optional manual tag IDs to assign directly instead of running LLM"),
            "generateTags", prop("boolean", "Whether LLM assigns closed tags (default true)"),
            "generateSummary", prop("boolean", "Whether LLM generates AI summary (default true)")),
            List.of("type", "id"))));

    return tools;
  }

  public List<Map<String, Object>> listResources(HttpServletRequest request) {
    String baseUrl = agentDiscoveryService.resolveBaseUrl(request);
    return List.of(
        Map.of(
            "uri", "pigeonpod://skill.md",
            "name", "PigeonPod SKILL.md",
            "description", "Complete REST & MCP usage manual for PigeonPod at " + baseUrl,
            "mimeType", "text/markdown"));
  }

  public Map<String, Object> readResource(String uri, HttpServletRequest request) {
    if ("pigeonpod://skill.md".equals(uri)) {
      return Map.of(
          "contents", List.of(Map.of(
              "uri", uri,
              "mimeType", "text/markdown",
              "text", agentDiscoveryService.buildSkillMarkdown(request))));
    }
    throw new BusinessException("Unknown MCP resource URI: " + uri);
  }

  public Map<String, Object> callTool(String name, Map<String, Object> arguments) {
    Map<String, Object> args = arguments == null ? Map.of() : arguments;
    try {
      Object payload = switch (name) {
        case "pigeon_status" -> handleStatus();
        case "pigeon_list_feeds" -> handleListFeeds(args);
        case "pigeon_get_feed" -> handleGetFeed(args);
        case "pigeon_preview_feed" -> {
          requireAdmin();
          yield feedService.fetch(Map.of("source", requireString(args, "sourceUrl")));
        }
        case "pigeon_add_feed" -> handleAddFeed(args);
        case "pigeon_update_feed_config" -> handleUpdateFeedConfig(args);
        case "pigeon_set_feed_access_mode" -> handleSetAccessMode(args);
        case "pigeon_refresh_feed" -> {
          requireAdmin();
          FeedType feedType = feedService.resolveType(requireString(args, "type"));
          yield feedService.refresh(feedType, requireString(args, "id"));
        }
        case "pigeon_delete_feed" -> handleDeleteFeed(args);
        case "pigeon_list_episodes" -> handleListEpisodes(args);
        case "pigeon_episode_action" -> handleEpisodeAction(args);
        case "pigeon_list_tags" -> feedTagService.listTags();
        case "pigeon_manage_bundle" -> handleManageBundle(args);
        case "pigeon_analyze_feed" -> handleAnalyzeFeed(args);
        default -> throw new BusinessException("Unknown MCP tool: " + name);
      };
      String jsonText = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(payload);
      return Map.of(
          "content", List.of(Map.of("type", "text", "text", jsonText)),
          "isError", false);
    } catch (Exception e) {
      log.info("[mcp] tool={} failed: {}", name, e.getMessage());
      return Map.of(
          "content", List.of(Map.of("type", "text", "text", "Error: " + e.getMessage())),
          "isError", true);
    }
  }

  private Map<String, Object> handleStatus() {
    requireAdmin();
    SystemConfig config = systemConfigService.getCurrentConfig();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("version", agentDiscoveryService.resolveVersion());
    result.put("baseUrl", config != null ? config.getBaseUrl() : null);
    result.put("publicRssEnabled", systemConfigService.isPublicRssEnabled());
    result.put("unifiedFeedAccessMode", systemConfigService.getUnifiedFeedAccessMode().name());
    result.put("llmEnabled", config != null && Boolean.TRUE.equals(config.getLlmEnabled()));
    result.put("tagCount", feedTagService.listTags().size());
    result.put("episodes", dashboardService.getStatistics());
    return result;
  }

  private Map<String, Object> handleListFeeds(Map<String, Object> args) {
    String kind = stringOrDefault(args, "kind", "all").toLowerCase(Locale.ROOT);
    String tagFilter = optionalString(args, "tagSlug");
    String query = optionalString(args, "query");
    String lowerQuery = query != null ? query.toLowerCase(Locale.ROOT) : null;

    List<Feed> feeds = ("bundle".equals(kind) || "bundles".equals(kind))
        ? List.of()
        : feedService.listAll().stream()
            .filter(f -> {
              if ("channel".equals(kind) || "channels".equals(kind)) {
                return f.getType() == FeedType.CHANNEL;
              }
              if ("playlist".equals(kind) || "playlists".equals(kind)) {
                return f.getType() == FeedType.PLAYLIST;
              }
              return true;
            })
            .filter(f -> matchesTagFilter(f, tagFilter))
            .filter(f -> lowerQuery == null
                || (f.getTitle() != null && f.getTitle().toLowerCase(Locale.ROOT).contains(lowerQuery))
                || (f.getCustomTitle() != null && f.getCustomTitle().toLowerCase(Locale.ROOT).contains(lowerQuery))
                || (f.getDescription() != null && f.getDescription().toLowerCase(Locale.ROOT).contains(lowerQuery)))
            .toList();

    List<FeedBundle> bundles = ("channel".equals(kind) || "playlist".equals(kind) || "feeds".equals(kind))
        ? List.of()
        : feedBundleService.listBundles().stream()
            .filter(b -> lowerQuery == null
                || (b.getTitle() != null && b.getTitle().toLowerCase(Locale.ROOT).contains(lowerQuery))
                || (b.getDescription() != null && b.getDescription().toLowerCase(Locale.ROOT).contains(lowerQuery)))
            .toList();

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("feeds", feeds);
    res.put("bundles", bundles);
    return res;
  }

  private Map<String, Object> handleGetFeed(Map<String, Object> args) {
    String typeRaw = requireString(args, "type");
    String id = requireString(args, "id");
    Map<String, Object> res = new LinkedHashMap<>();
    if ("bundle".equalsIgnoreCase(typeRaw)) {
      res.put("bundle", feedBundleService.getBundle(id));
      res.put("subscribeInfo", feedBundleService.getSubscribeInfo(id));
      return res;
    }
    if ("unified".equalsIgnoreCase(typeRaw) || "all".equalsIgnoreCase(id)) {
      res.put("feed", feedService.unifiedDetail());
      res.put("subscribeInfo", feedService.getUnifiedSubscribeInfo());
      return res;
    }
    FeedType feedType = feedService.resolveType(typeRaw);
    res.put("feed", feedService.detail(feedType, id));
    res.put("subscribeInfo", feedService.getSubscribeInfo(feedType, id));
    return res;
  }

  private Object handleAddFeed(Map<String, Object> args) {
    requireAdmin();
    String sourceUrl = requireString(args, "sourceUrl");
    FeedPack<? extends Feed> pack = feedService.fetch(Map.of("source", sourceUrl));
    if (pack == null || pack.getFeed() == null) {
      throw new BusinessException("Unable to resolve feed from sourceUrl: " + sourceUrl);
    }
    Feed resolved = pack.getFeed();
    FeedType feedType = resolved.getType();
    @SuppressWarnings("unchecked")
    Map<String, Object> payload = objectMapper.convertValue(resolved, Map.class);
    args.forEach((key, value) -> {
      if (!"sourceUrl".equals(key) && value != null) {
        payload.put(key, value);
      }
    });
    if (args.get("accessMode") instanceof String modeStr) {
      RssAccessMode mode = RssAccessMode.resolve(modeStr, null);
      payload.put("accessMode", mode.name());
      payload.put("publicLinkEnabled", mode == RssAccessMode.PUBLIC);
    }
    return feedService.add(feedType, payload);
  }

  @SuppressWarnings("unchecked")
  private Object handleUpdateFeedConfig(Map<String, Object> args) {
    requireAdmin();
    String typeRaw = requireString(args, "type");
    String id = requireString(args, "id");
    Object configObj = args.get("config");
    if (!(configObj instanceof Map<?, ?> rawMap)) {
      throw new BusinessException("config must be a JSON object");
    }
    Map<String, Object> patch = new LinkedHashMap<>();
    rawMap.forEach((k, v) -> {
      if (k != null) {
        patch.put(String.valueOf(k), v);
      }
    });
    return feedService.patchConfig(typeRaw, id, patch);
  }

  private Object handleSetAccessMode(Map<String, Object> args) {
    requireAdmin();
    String typeRaw = requireString(args, "type");
    String id = requireString(args, "id");
    String accessMode = requireString(args, "accessMode");
    if ("bundle".equalsIgnoreCase(typeRaw)) {
      return feedBundleService.updateAccessMode(id, RssAccessMode.resolve(accessMode, null));
    }
    if ("unified".equalsIgnoreCase(typeRaw) || "all".equalsIgnoreCase(id)) {
      return feedService.updateUnifiedAccessMode(accessMode);
    }
    FeedType feedType = feedService.resolveType(typeRaw);
    return feedService.updateAccessMode(feedType, id, accessMode);
  }

  private Map<String, Object> handleDeleteFeed(Map<String, Object> args) {
    requireAdmin();
    if (!Boolean.TRUE.equals(args.get("confirm"))) {
      throw new BusinessException("Deletion aborted: set confirm=true to delete this feed.");
    }
    String typeRaw = requireString(args, "type");
    String id = requireString(args, "id");
    if ("bundle".equalsIgnoreCase(typeRaw)) {
      feedBundleService.deleteBundle(id);
    } else {
      feedService.delete(feedService.resolveType(typeRaw), id);
    }
    return Map.of("deleted", true, "type", typeRaw, "id", id);
  }

  private Object handleListEpisodes(Map<String, Object> args) {
    int pageNum = args.get("page") instanceof Number n ? Math.max(1, n.intValue()) : 1;
    int pageSize = args.get("size") instanceof Number n ? Math.min(100, Math.max(1, n.intValue())) : 20;
    String feedId = optionalString(args, "feedId");
    String search = optionalString(args, "search");
    Page<Episode> page = new Page<>(pageNum, pageSize);

    if (StringUtils.hasText(feedId)) {
      if (Boolean.TRUE.equals(args.get("isBundle"))) {
        return feedBundleService.bundleEpisodePage(feedId, page, search, "default");
      }
      return episodeService.episodePage(feedId, page, search, "default", "all");
    }

    requireAdmin();
    String statusStr = stringOrDefault(args, "status", "COMPLETED").toUpperCase(Locale.ROOT);
    EpisodeStatus status = EpisodeStatus.valueOf(statusStr);
    return dashboardService.getEpisodesByStatus(status, page);
  }

  private Map<String, Object> handleEpisodeAction(Map<String, Object> args) {
    requireAdmin();
    String action = requireString(args, "action").toLowerCase(Locale.ROOT);
    String episodeId = requireString(args, "episodeId");
    switch (action) {
      case "download" -> episodeService.manualDownloadEpisode(episodeId);
      case "retry" -> episodeService.retryEpisode(episodeId);
      case "cancel" -> episodeService.cancelPendingEpisode(episodeId);
      case "delete" -> {
        episodeService.deleteEpisodeById(episodeId);
      }
      default -> throw new BusinessException("Unsupported episode action: " + action);
    }
    return Map.of("ok", true, "action", action, "episodeId", episodeId);
  }

  private Object handleManageBundle(Map<String, Object> args) {
    requireAdmin();
    String action = requireString(args, "action").toLowerCase(Locale.ROOT);
    Map<String, Object> normalized = normalizeBundleArgs(args);
    return switch (action) {
      case "create" -> feedBundleService.createBundle(objectMapper.convertValue(normalized, FeedBundle.class));
      case "update" -> {
        String id = requireString(normalized, "id");
        FeedBundle existing = feedBundleService.getBundle(id);
        FeedBundle merged = mergeBundleFields(existing, normalized);
        yield feedBundleService.updateBundle(id, merged);
      }
      default -> throw new BusinessException("Unsupported bundle action: " + action + " (use create or update)");
    };
  }

  private Map<String, Object> normalizeBundleArgs(Map<String, Object> args) {
    Map<String, Object> normalized = new LinkedHashMap<>();
    if (args == null) {
      return normalized;
    }
    Set<String> csvFields = Set.of(
        "ruleTagIds", "ruleSources", "ruleFeedTypes", "ruleDownloadTypes",
        "ruleLanguages", "includeFeedKeys", "excludeFeedKeys");
    args.forEach((key, value) -> {
      if (key == null || "action".equals(key)) {
        return;
      }
      if (csvFields.contains(key) && value instanceof List<?> list) {
        String joined = list.stream()
            .filter(item -> item != null && StringUtils.hasText(String.valueOf(item)))
            .map(item -> String.valueOf(item).trim())
            .collect(java.util.stream.Collectors.joining(","));
        normalized.put(key, joined);
      } else {
        normalized.put(key, value);
      }
    });
    return normalized;
  }

  private FeedBundle mergeBundleFields(FeedBundle existing, Map<String, Object> args) {
    @SuppressWarnings("unchecked")
    Map<String, Object> merged = objectMapper.convertValue(existing, Map.class);
    args.forEach((key, value) -> {
      if (!"action".equals(key) && !"id".equals(key) && value != null) {
        merged.put(key, value);
      }
    });
    return objectMapper.convertValue(merged, FeedBundle.class);
  }

  private Object handleAnalyzeFeed(Map<String, Object> args) {
    requireAdmin();
    FeedType feedType = feedService.resolveType(requireString(args, "type"));
    String id = requireString(args, "id");
    if (args.get("tagIds") instanceof List<?> rawList) {
      List<String> tagIds = rawList.stream().filter(x -> x != null).map(String::valueOf).toList();
      return feedTagService.setFeedTags(feedType, id, tagIds, "MANUAL");
    }
    boolean generateTags = !args.containsKey("generateTags") || Boolean.TRUE.equals(args.get("generateTags"));
    boolean generateSummary = !args.containsKey("generateSummary") || Boolean.TRUE.equals(args.get("generateSummary"));
    return llmService.analyzeFeed(feedType, id, generateTags, generateSummary);
  }

  private boolean matchesTagFilter(Feed feed, String tagFilter) {
    if (!StringUtils.hasText(tagFilter)) {
      return true;
    }
    List<FeedTag> tags = feed.getTags();
    if (tags == null || tags.isEmpty()) {
      return false;
    }
    String target = tagFilter.trim();
    return tags.stream().anyMatch(tag -> target.equalsIgnoreCase(tag.getId())
        || target.equalsIgnoreCase(tag.getSlug())
        || target.equalsIgnoreCase(tag.getName()));
  }

  protected void requireAdmin() {
    StpUtil.checkRole("admin");
  }

  private String requireString(Map<String, Object> args, String key) {
    String val = optionalString(args, key);
    if (!StringUtils.hasText(val)) {
      throw new BusinessException("Missing required argument: " + key);
    }
    return val;
  }

  private String optionalString(Map<String, Object> args, String key) {
    Object val = args.get(key);
    return val == null ? null : String.valueOf(val).trim();
  }

  private String stringOrDefault(Map<String, Object> args, String key, String defaultValue) {
    String val = optionalString(args, key);
    return StringUtils.hasText(val) ? val : defaultValue;
  }

  private Map<String, Object> toolDef(String name, String description, Map<String, Object> inputSchema) {
    return Map.of(
        "name", name,
        "description", description,
        "inputSchema", inputSchema);
  }

  private Map<String, Object> schema(Map<String, Object> properties, List<String> required) {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", properties);
    if (required != null && !required.isEmpty()) {
      schema.put("required", required);
    }
    return schema;
  }

  private Map<String, Object> prop(String type, String description) {
    if ("array".equals(type)) {
      return Map.of("type", "array", "items", Map.of("type", "string"), "description", description);
    }
    return Map.of("type", type, "description", description);
  }
}
