package top.asimov.pigeon.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.ChannelMapper;
import top.asimov.pigeon.mapper.EpisodeMapper;
import top.asimov.pigeon.mapper.PlaylistMapper;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.Episode;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.Playlist;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.FeedType;

/**
 * OpenAI-compatible LLM integration for global taxonomy discovery, closed-set feed classification, and summaries.
 */
@Slf4j
@Service
public class LlmService {

  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(40);
  private static final List<String> TAG_COLOR_PALETTE = List.of(
      "indigo", "cyan", "teal", "blue", "orange", "violet", "grape", "pink", "green");

  private final SystemConfigService systemConfigService;
  private final FeedTagService feedTagService;
  private final ChannelMapper channelMapper;
  private final PlaylistMapper playlistMapper;
  private final EpisodeMapper episodeMapper;
  private final ObjectMapper objectMapper;
  private final TransactionTemplate transactionTemplate;
  private final HttpClient httpClient;
  private final Object dbWriteLock = new Object();
  private final ExecutorService batchExecutor = Executors.newFixedThreadPool(3, runnable -> {
    Thread t = new Thread(runnable, "llm-batch-worker");
    t.setDaemon(true);
    return t;
  });
  private final AtomicBoolean batchRunning = new AtomicBoolean(false);
  private final Object batchLock = new Object();
  private final AtomicReference<Map<String, Object>> batchStatusRef = new AtomicReference<>(
      Map.of(
          "running", false,
          "total", 0,
          "processed", 0,
          "succeeded", 0,
          "failed", 0,
          "skipped", 0,
          "currentFeedTitle", "",
          "onlyUntagged", true));

  public LlmService(
      SystemConfigService systemConfigService,
      FeedTagService feedTagService,
      ChannelMapper channelMapper,
      PlaylistMapper playlistMapper,
      EpisodeMapper episodeMapper,
      ObjectMapper objectMapper) {
    this(systemConfigService, feedTagService, channelMapper, playlistMapper,
        episodeMapper, objectMapper, null);
  }

  @Autowired
  public LlmService(
      SystemConfigService systemConfigService,
      FeedTagService feedTagService,
      ChannelMapper channelMapper,
      PlaylistMapper playlistMapper,
      EpisodeMapper episodeMapper,
      ObjectMapper objectMapper,
      @Autowired(required = false) PlatformTransactionManager transactionManager) {
    this.systemConfigService = systemConfigService;
    this.feedTagService = feedTagService;
    this.channelMapper = channelMapper;
    this.playlistMapper = playlistMapper;
    this.episodeMapper = episodeMapper;
    this.objectMapper = objectMapper;
    this.transactionTemplate = transactionManager != null
        ? new TransactionTemplate(transactionManager)
        : null;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build();
  }

  @PreDestroy
  public void shutdown() {
    batchExecutor.shutdownNow();
  }

  public Map<String, Object> testConnection(String baseUrlOverride, String apiKeyOverride,
      String modelOverride) {
    SystemConfig cfg = systemConfigService.getCurrentConfig();
    String baseUrl = StringUtils.hasText(baseUrlOverride) ? baseUrlOverride.trim() : cfg.getLlmBaseUrl();
    String savedBase = canonicalizeBaseUrl(cfg.getLlmBaseUrl());
    String requestedBase = canonicalizeBaseUrl(baseUrl);
    boolean sameSavedEndpoint = StringUtils.hasText(savedBase) && savedBase.equals(requestedBase);
    // Never forward a saved API key to a newly entered/different provider URL unless explicitly supplied
    String apiKey = StringUtils.hasText(apiKeyOverride)
        ? apiKeyOverride.trim()
        : (sameSavedEndpoint ? cfg.getLlmApiKey() : null);
    String model = StringUtils.hasText(modelOverride) ? modelOverride.trim() : cfg.getLlmModel();

    if (!StringUtils.hasText(baseUrl) || !StringUtils.hasText(model)) {
      throw new BusinessException("LLM Base URL and Model are required");
    }
    validateProviderBaseUrl(baseUrl);

    long started = System.currentTimeMillis();
    String content = invokeChatCompletion(
        baseUrl,
        apiKey,
        model,
        "You are a health-check probe. Reply concisely with JSON {\"ok\":true}.",
        "Ping");
    long latencyMs = System.currentTimeMillis() - started;

    return Map.of(
        "ok", true,
        "endpoint", resolveChatCompletionsUrl(baseUrl),
        "model", model,
        "latencyMs", latencyMs,
        "sampleReply", content == null ? "" : content.trim());
  }

  /**
   * Global corpus pass: gives the LLM a bird's-eye view of ALL subscribed channels & playlists
   * so it can propose a clean, balanced closed-vocabulary tag taxonomy tailored to the library.
   */
  public Map<String, Object> suggestGlobalTaxonomy(int targetCount) {
    SystemConfig cfg = ensureLlmReady();
    int desiredCount = Math.max(4, Math.min(18, targetCount));

    List<Feed> allFeeds = new ArrayList<>();
    List<Channel> channels = channelMapper.selectList(null);
    if (channels != null) allFeeds.addAll(channels);
    List<Playlist> playlists = playlistMapper.selectList(null);
    if (playlists != null) allFeeds.addAll(playlists);

    if (allFeeds.isEmpty()) {
      throw new BusinessException("No subscribed channels or playlists found to analyze");
    }

    StringBuilder catalog = new StringBuilder();
    int limit = Math.min(allFeeds.size(), 150);
    for (int i = 0; i < limit; i++) {
      Feed feed = allFeeds.get(i);
      String title = StringUtils.hasText(feed.getCustomTitle()) ? feed.getCustomTitle() : feed.getTitle();
      String desc = StringUtils.hasText(feed.getDescription())
          ? feed.getDescription().replaceAll("\\s+", " ").trim() : "";
      if (desc.length() > 110) {
        desc = desc.substring(0, 110);
      }
      catalog.append(i + 1).append(". [")
          .append(StringUtils.hasText(feed.getSource()) ? feed.getSource() : "YOUTUBE")
          .append("] ").append(title);
      if (StringUtils.hasText(desc)) {
        catalog.append(" — ").append(desc);
      }
      catalog.append("\n");
    }

    String systemPrompt = """
        You are an editorial taxonomist designing a clean, mutually complementary CLOSED SET of topic tags for a user's entire podcast library.
        RULES:
        1. Look at the ENTIRE catalog globally first. Design around %d high-level, reusable category tags that collectively cover all subscriptions.
        2. Avoid overly narrow per-channel names, host names, or literal title fragments.
        3. Respond ONLY with valid JSON:
           {"tags": [{"slug": "kebab-case-ascii", "name": "Short Label (Traditional Chinese if catalog has Chinese channels)", "description": "Clear semantic scope explaining which shows belong here", "color": "indigo|blue|cyan|teal|green|orange|violet|grape|pink"}]}
        """.formatted(desiredCount);

    String userPrompt = "Total subscribed feeds: " + allFeeds.size() + "\n\nSUBSCRIPTION CATALOG:\n" + catalog;

    String rawReply = invokeChatCompletion(
        cfg.getLlmBaseUrl(), cfg.getLlmApiKey(), cfg.getLlmModel(), systemPrompt, userPrompt);

    List<FeedTag> proposed = parseSuggestedTaxonomy(rawReply);
    if (proposed.isEmpty()) {
      throw new BusinessException("LLM did not return any valid tags in JSON format");
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("feedCount", allFeeds.size());
    result.put("proposedTags", proposed);
    return result;
  }

  public List<FeedTag> parseSuggestedTaxonomy(String rawReply) {
    if (!StringUtils.hasText(rawReply)) {
      return Collections.emptyList();
    }
    String jsonText = extractJsonObject(rawReply);
    List<FeedTag> parsed = new ArrayList<>();
    Set<String> seenSlugs = new LinkedHashSet<>();

    try {
      JsonNode root = objectMapper.readTree(jsonText);
      JsonNode arr = root.has("tags") ? root.get("tags") : (root.isArray() ? root : null);
      if (arr != null && arr.isArray()) {
        int colorIdx = 0;
        for (JsonNode item : arr) {
          if (item == null || !item.isObject()) continue;
          String name = item.path("name").asText("").trim();
          if (!StringUtils.hasText(name)) continue;
          String slug = item.path("slug").asText("").trim().toLowerCase(Locale.ROOT)
              .replaceAll("[^a-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
          if (!StringUtils.hasText(slug)) {
            slug = "tag-" + (parsed.size() + 1);
          }
          if (!seenSlugs.add(slug)) continue;
          String description = item.path("description").asText("").trim();
          String color = item.path("color").asText("").trim().toLowerCase(Locale.ROOT);
          if (!TAG_COLOR_PALETTE.contains(color)) {
            color = TAG_COLOR_PALETTE.get(colorIdx % TAG_COLOR_PALETTE.size());
          }
          colorIdx++;
          parsed.add(FeedTag.builder()
              .slug(slug)
              .name(name)
              .description(description)
              .color(color)
              .build());
        }
      }
    } catch (Exception e) {
      log.warn("[llm] failed to parse suggested taxonomy: {}", e.getMessage());
    }
    return parsed;
  }

  public Map<String, Object> analyzeFeed(FeedType feedType, String feedId,
      boolean generateTags, boolean generateSummary) {
    SystemConfig cfg = ensureLlmReady();
    Feed feed = loadFeed(feedType, feedId);
    List<FeedTag> allowedTags = feedTagService.listTags();
    if (generateTags && allowedTags.isEmpty()) {
      throw new BusinessException("Please define at least one allowed tag before running AI tagging");
    }

    int maxTags = cfg.getLlmMaxTagsPerFeed() != null && cfg.getLlmMaxTagsPerFeed() > 0
        ? cfg.getLlmMaxTagsPerFeed() : 3;

    List<Episode> recentEpisodes = loadRecentEpisodes(feedType, feedId);
    StringBuilder context = new StringBuilder();
    context.append("Feed Title: ").append(
        StringUtils.hasText(feed.getCustomTitle()) ? feed.getCustomTitle() : feed.getTitle()).append("\n");
    context.append("Source Platform: ").append(
        StringUtils.hasText(feed.getSource()) ? feed.getSource() : "YOUTUBE").append("\n");
    context.append("Feed Type: ").append(feedType.name()).append("\n");
    if (StringUtils.hasText(feed.getDescription())) {
      String desc = feed.getDescription().trim();
      context.append("Original Description: ")
          .append(desc.length() > 600 ? desc.substring(0, 600) : desc).append("\n");
    }
    if (!recentEpisodes.isEmpty()) {
      context.append("Recent Episode Titles:\n");
      for (Episode ep : recentEpisodes) {
        if (StringUtils.hasText(ep.getTitle())) {
          context.append("- ").append(ep.getTitle().trim()).append("\n");
        }
      }
    }

    StringBuilder taxonomyPrompt = new StringBuilder();
    taxonomyPrompt.append("ALLOWED_TAGS (CLOSED SET - choose ONLY from these slugs):\n");
    for (FeedTag tag : allowedTags) {
      taxonomyPrompt.append("- slug=\"").append(tag.getSlug())
          .append("\" | name=\"").append(tag.getName()).append("\"");
      if (StringUtils.hasText(tag.getDescription())) {
        taxonomyPrompt.append(" | meaning=\"").append(tag.getDescription()).append("\"");
      }
      taxonomyPrompt.append("\n");
    }

    String systemPrompt = """
        You are a podcast & video channel classifier and editorial assistant.
        STRICT RULE FOR TAGS:
        1. You MUST select between 1 and %d tags strictly from ALLOWED_TAGS by overall semantic topic.
        2. NEVER invent new tag names, NEVER slice arbitrary words from titles, and NEVER return slugs outside ALLOWED_TAGS.
        3. Respond ONLY with a valid JSON object matching:
           {"tagSlugs": ["slug1", "slug2"], "summary": "concise 1-2 sentence overview in the channel's primary language (Traditional Chinese if Chinese channel)"}
        4. If summary is not requested or unclear, return empty string for summary.
        """.formatted(maxTags);

    String userPrompt = (generateTags ? taxonomyPrompt.toString() + "\n" : "Set tagSlugs to [].\n")
        + "Generate summary: " + generateSummary + "\n\n"
        + context;

    String rawReply = invokeChatCompletion(
        cfg.getLlmBaseUrl(), cfg.getLlmApiKey(), cfg.getLlmModel(), systemPrompt, userPrompt);

    ClassificationOutput parsed = parseClassificationReply(rawReply, allowedTags, maxTags);
    if (generateTags && (!parsed.valid() || parsed.tagSlugs().isEmpty())) {
      throw new BusinessException(
          "LLM returned invalid JSON or zero closed tags; keeping existing tags intact");
    }

    String generatedSummary = generateSummary && StringUtils.hasText(parsed.summary())
        ? parsed.summary().trim()
        : null;

    LocalDateTime now = LocalDateTime.now();
    Map<String, Object> persisted;
    synchronized (dbWriteLock) {
      if (transactionTemplate != null) {
        persisted = transactionTemplate.execute(status -> persistClassificationAndMetadata(
            feedType, feedId, generateTags, parsed.tagSlugs(), generatedSummary, now));
      } else {
        persisted = persistClassificationAndMetadata(
            feedType, feedId, generateTags, parsed.tagSlugs(), generatedSummary, now);
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("feedType", feedType.name());
    result.put("feedId", feedId);
    result.put("tags", persisted != null ? persisted.get("tags") : List.of());
    result.put("aiSummary", persisted != null ? persisted.get("aiSummary") : null);
    result.put("aiTaggedAt", now);
    return result;
  }

  private Map<String, Object> persistClassificationAndMetadata(FeedType feedType, String feedId,
      boolean generateTags, List<String> tagSlugs, String generatedSummary, LocalDateTime taggedAt) {
    List<FeedTag> assignedTags = generateTags
        ? feedTagService.setFeedTags(feedType, feedId, tagSlugs, "LLM")
        : feedTagService.getTagsForFeed(feedType, feedId);
    String effectiveSummary = persistFeedAiMetadata(feedType, feedId, generatedSummary, taggedAt);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("tags", assignedTags);
    out.put("aiSummary", effectiveSummary);
    return out;
  }

  public Map<String, Object> getBatchAnalyzeStatus() {
    return batchStatusRef.get();
  }

  /**
   * Starts an asynchronous batch classification across all (or untagged) feeds so reverse proxies
   * like Cloudflare never hit 524 timeouts on large subscription libraries.
   */
  public Map<String, Object> startBatchAnalyzeFeeds(boolean onlyUntagged) {
    synchronized (batchLock) {
      if (!batchRunning.compareAndSet(false, true)) {
        return batchStatusRef.get();
      }
      batchStatusRef.set(Map.of(
          "running", true,
          "total", 0,
          "processed", 0,
          "succeeded", 0,
          "failed", 0,
          "skipped", 0,
          "currentFeedTitle", "",
          "onlyUntagged", onlyUntagged));
    }

    try {
      SystemConfig cfg = ensureLlmReady();
      if (feedTagService.listTags().isEmpty()) {
        throw new BusinessException("Please define at least one allowed tag before running AI scan");
      }
      boolean genSummary = Boolean.TRUE.equals(cfg.getLlmAutoSummaryEnabled());

      record TargetFeed(FeedType type, String id, String title) {}
      List<TargetFeed> targets = new ArrayList<>();
      int skippedCount = 0;

      List<Channel> channels = channelMapper.selectList(null);
      if (channels != null) {
        for (Channel ch : channels) {
          if (onlyUntagged && ch.getAiTaggedAt() != null) {
            skippedCount++;
            continue;
          }
          targets.add(new TargetFeed(FeedType.CHANNEL, ch.getId(),
              StringUtils.hasText(ch.getCustomTitle()) ? ch.getCustomTitle() : ch.getTitle()));
        }
      }

      List<Playlist> playlists = playlistMapper.selectList(null);
      if (playlists != null) {
        for (Playlist pl : playlists) {
          if (onlyUntagged && pl.getAiTaggedAt() != null) {
            skippedCount++;
            continue;
          }
          targets.add(new TargetFeed(FeedType.PLAYLIST, pl.getId(),
              StringUtils.hasText(pl.getCustomTitle()) ? pl.getCustomTitle() : pl.getTitle()));
        }
      }

      final int total = targets.size();
      final int skipped = skippedCount;

      if (total == 0) {
        Map<String, Object> doneNow = Map.of(
            "running", false,
            "total", 0,
            "processed", 0,
            "succeeded", 0,
            "failed", 0,
            "skipped", skipped,
            "currentFeedTitle", "",
            "onlyUntagged", onlyUntagged,
            "finishedAt", LocalDateTime.now().toString());
        synchronized (batchLock) {
          batchStatusRef.set(doneNow);
          batchRunning.set(false);
        }
        return doneNow;
      }

      synchronized (batchLock) {
        batchStatusRef.set(Map.of(
            "running", true,
            "total", total,
            "processed", 0,
            "succeeded", 0,
            "failed", 0,
            "skipped", skipped,
            "currentFeedTitle", targets.get(0).title(),
            "onlyUntagged", onlyUntagged));
      }

      AtomicInteger processed = new AtomicInteger(0);
      AtomicInteger succeeded = new AtomicInteger(0);
      AtomicInteger failed = new AtomicInteger(0);
      AtomicReference<String> lastError = new AtomicReference<>("");

      CompletableFuture.runAsync(() -> {
        try {
          List<CompletableFuture<Void>> futures = new ArrayList<>();
          for (TargetFeed target : targets) {
            futures.add(CompletableFuture.runAsync(() -> {
              boolean ok = false;
              try {
                analyzeFeed(target.type(), target.id(), true, genSummary);
                ok = true;
              } catch (Exception e) {
                lastError.set(e.getMessage() != null ? e.getMessage() : "Unknown error");
                log.warn("[llm] batch analyze {} {} failed: {}",
                    target.type(), target.id(), e.getMessage());
              } finally {
                synchronized (batchLock) {
                  int done = processed.incrementAndGet();
                  int okCount = ok ? succeeded.incrementAndGet() : succeeded.get();
                  int failCount = ok ? failed.get() : failed.incrementAndGet();
                  Map<String, Object> progress = new LinkedHashMap<>();
                  progress.put("running", true);
                  progress.put("total", total);
                  progress.put("processed", done);
                  progress.put("succeeded", okCount);
                  progress.put("failed", failCount);
                  progress.put("skipped", skipped);
                  progress.put("currentFeedTitle", target.title());
                  progress.put("onlyUntagged", onlyUntagged);
                  progress.put("lastError", lastError.get());
                  batchStatusRef.set(progress);
                }
              }
            }, batchExecutor));
          }
          CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } finally {
          synchronized (batchLock) {
            Map<String, Object> completed = new LinkedHashMap<>();
            completed.put("running", false);
            completed.put("total", total);
            completed.put("processed", processed.get());
            completed.put("succeeded", succeeded.get());
            completed.put("failed", failed.get());
            completed.put("skipped", skipped);
            completed.put("currentFeedTitle", "");
            completed.put("onlyUntagged", onlyUntagged);
            completed.put("lastError", lastError.get());
            completed.put("finishedAt", LocalDateTime.now().toString());
            batchStatusRef.set(completed);
            batchRunning.set(false);
          }
        }
      });

      return batchStatusRef.get();
    } catch (RuntimeException e) {
      synchronized (batchLock) {
        batchStatusRef.set(Map.of(
            "running", false,
            "total", 0,
            "processed", 0,
            "succeeded", 0,
            "failed", 0,
            "skipped", 0,
            "currentFeedTitle", "",
            "onlyUntagged", onlyUntagged,
            "lastError", e.getMessage() != null ? e.getMessage() : "Error"));
        batchRunning.set(false);
      }
      throw e;
    }
  }

  @Transactional
  public Map<String, Object> summarizeEpisode(String episodeId) {
    SystemConfig cfg = ensureLlmReady();
    Episode episode = episodeMapper.selectById(episodeId);
    if (episode == null) {
      throw new BusinessException("Episode not found: " + episodeId);
    }

    String systemPrompt = """
        You summarize podcast/video episodes clearly for listeners.
        Write a concise 2-3 sentence summary highlighting the core topics and key takeaway.
        Match the language of the episode title (use Traditional Chinese if Chinese).
        Do not include URLs, promo codes, or sponsor spam. Return plain text only.
        """;
    String desc = StringUtils.hasText(episode.getDescription())
        ? episode.getDescription().trim()
        : "";
    if (desc.length() > 1800) {
      desc = desc.substring(0, 1800);
    }
    String userPrompt = "Title: " + episode.getTitle() + "\nDescription:\n" + desc;

    String summary = invokeChatCompletion(
        cfg.getLlmBaseUrl(), cfg.getLlmApiKey(), cfg.getLlmModel(), systemPrompt, userPrompt);
    String cleanSummary = summary != null ? summary.trim() : "";
    episode.setAiSummary(cleanSummary);
    episodeMapper.updateById(episode);

    return Map.of(
        "episodeId", episodeId,
        "aiSummary", cleanSummary);
  }

  /**
   * Parses the LLM response and strictly filters tags against the closed allowlist.
   */
  public ClassificationOutput parseClassificationReply(String rawReply, List<FeedTag> allowedTags,
      int maxTags) {
    if (!StringUtils.hasText(rawReply)) {
      return new ClassificationOutput(List.of(), "", false);
    }
    String jsonText = extractJsonObject(rawReply);

    Map<String, FeedTag> allowLookup = new LinkedHashMap<>();
    if (allowedTags != null) {
      for (FeedTag tag : allowedTags) {
        if (StringUtils.hasText(tag.getSlug())) {
          allowLookup.put(tag.getSlug().trim().toLowerCase(Locale.ROOT), tag);
        }
        if (StringUtils.hasText(tag.getName())) {
          allowLookup.put(tag.getName().trim().toLowerCase(Locale.ROOT), tag);
        }
        if (StringUtils.hasText(tag.getId())) {
          allowLookup.put(tag.getId().trim().toLowerCase(Locale.ROOT), tag);
        }
      }
    }

    Set<String> matchedSlugs = new LinkedHashSet<>();
    String summary = "";
    boolean validJson = false;

    try {
      JsonNode root = objectMapper.readTree(jsonText);
      JsonNode tagsNode = root.has("tagSlugs") ? root.get("tagSlugs") : root.get("tags");
      if (root.isObject() && tagsNode != null && tagsNode.isArray()) {
        validJson = true;
        for (JsonNode item : tagsNode) {
          if (item == null || item.isNull()) continue;
          String candidate = item.asText("").trim().toLowerCase(Locale.ROOT);
          FeedTag matched = allowLookup.get(candidate);
          if (matched != null) {
            matchedSlugs.add(matched.getSlug());
            if (matchedSlugs.size() >= Math.max(1, maxTags)) {
              break;
            }
          }
        }
      }
      if (root.has("summary") && !root.get("summary").isNull()) {
        summary = root.get("summary").asText("").trim();
      }
    } catch (Exception e) {
      log.warn("[llm] JSON parse fallback for reply: {}", e.getMessage());
    }

    return new ClassificationOutput(new ArrayList<>(matchedSlugs), summary, validJson);
  }

  public static void validateProviderBaseUrl(String rawUrl) {
    if (!StringUtils.hasText(rawUrl)) {
      return;
    }
    try {
      URI uri = URI.create(rawUrl.trim());
      String scheme = uri.getScheme();
      int port = uri.getPort();
      if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
          || !StringUtils.hasText(uri.getHost())
          || uri.getRawFragment() != null
          || port > 65535
          || port < -1) {
        throw new BusinessException("LLM Base URL must be a valid http:// or https:// URL without fragments");
      }
    } catch (IllegalArgumentException e) {
      throw new BusinessException("LLM Base URL is malformed: " + e.getMessage());
    }
  }

  public static String canonicalizeBaseUrl(String rawUrl) {
    if (!StringUtils.hasText(rawUrl)) {
      return "";
    }
    String trimmed = rawUrl.trim();
    try {
      URI uri = URI.create(trimmed);
      if (!StringUtils.hasText(uri.getScheme()) || !StringUtils.hasText(uri.getHost())) {
        return trimmed.replaceAll("/+$", "");
      }
      String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
      String host = uri.getHost().toLowerCase(Locale.ROOT);
      int port = uri.getPort();
      boolean defaultPort = ("http".equals(scheme) && port == 80)
          || ("https".equals(scheme) && port == 443)
          || port <= 0;
      String path = uri.getRawPath() == null ? "" : uri.getRawPath().replaceAll("/+$", "");
      String query = StringUtils.hasText(uri.getRawQuery()) ? "?" + uri.getRawQuery() : "";
      String authority = defaultPort ? scheme + "://" + host : scheme + "://" + host + ":" + port;
      return authority + path + query;
    } catch (Exception ignored) {
      return trimmed.replaceAll("/+$", "");
    }
  }

  public static String resolveChatCompletionsUrl(String rawBaseUrl) {
    String canonical = canonicalizeBaseUrl(rawBaseUrl);
    if (!StringUtils.hasText(canonical)) {
      return "/v1/chat/completions";
    }
    int qIdx = canonical.indexOf('?');
    String basePart = qIdx >= 0 ? canonical.substring(0, qIdx) : canonical;
    String queryPart = qIdx >= 0 ? canonical.substring(qIdx) : "";
    String resolvedPath;
    if (basePart.endsWith("/chat/completions")) {
      resolvedPath = basePart;
    } else if (basePart.endsWith("/v1") || basePart.matches(".*/v\\d+$")) {
      resolvedPath = basePart + "/chat/completions";
    } else {
      resolvedPath = basePart + "/v1/chat/completions";
    }
    return resolvedPath + queryPart;
  }

  protected String invokeChatCompletion(String baseUrl, String apiKey, String model,
      String systemPrompt, String userPrompt) {
    String endpoint = resolveChatCompletionsUrl(baseUrl);
    try {
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("model", model);
      body.put("temperature", 0.2);
      body.put("messages", List.of(
          Map.of("role", "system", "content", systemPrompt),
          Map.of("role", "user", "content", userPrompt)));

      String payloadJson = objectMapper.writeValueAsString(body);
      HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
          .uri(URI.create(endpoint))
          .timeout(REQUEST_TIMEOUT)
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8));
      if (StringUtils.hasText(apiKey)) {
        reqBuilder.header("Authorization", "Bearer " + apiKey.trim());
      }

      HttpResponse<String> response = httpClient.send(
          reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        String errBody = response.body() == null ? "" : response.body();
        if (errBody.length() > 300) errBody = errBody.substring(0, 300);
        throw new BusinessException(
            "LLM provider returned HTTP " + response.statusCode() + ": " + errBody);
      }

      JsonNode json = objectMapper.readTree(response.body());
      JsonNode choices = json.path("choices");
      if (choices.isArray() && !choices.isEmpty()) {
        return choices.get(0).path("message").path("content").asText("");
      }
      throw new BusinessException("LLM provider returned empty choices");
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException("LLM request failed: " + e.getMessage());
    }
  }

  private SystemConfig ensureLlmReady() {
    SystemConfig cfg = systemConfigService.getCurrentConfig();
    if (!Boolean.TRUE.equals(cfg.getLlmEnabled())) {
      throw new BusinessException("LLM assistant is disabled in System Settings");
    }
    if (!StringUtils.hasText(cfg.getLlmBaseUrl()) || !StringUtils.hasText(cfg.getLlmModel())) {
      throw new BusinessException("LLM Base URL and Model must be configured");
    }
    return cfg;
  }

  private Feed loadFeed(FeedType feedType, String feedId) {
    Feed feed = switch (feedType) {
      case CHANNEL -> channelMapper.selectById(feedId);
      case PLAYLIST -> playlistMapper.selectById(feedId);
    };
    if (feed == null) {
      throw new BusinessException("Feed not found: " + feedType + ":" + feedId);
    }
    return feed;
  }

  private List<Episode> loadRecentEpisodes(FeedType feedType, String feedId) {
    if (feedType == FeedType.PLAYLIST) {
      List<Episode> eps = episodeMapper.selectEpisodesByPlaylistId(feedId);
      if (eps == null) return List.of();
      return eps.size() > 8 ? eps.subList(0, 8) : eps;
    }
    LambdaQueryWrapper<Episode> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(Episode::getChannelId, feedId)
        .orderByDesc(Episode::getPublishedAt)
        .last("LIMIT 8");
    List<Episode> eps = episodeMapper.selectList(wrapper);
    return eps != null ? eps : List.of();
  }

  private String persistFeedAiMetadata(FeedType feedType, String feedId, String generatedSummary,
      LocalDateTime taggedAt) {
    if (feedType == FeedType.CHANNEL) {
      Channel ch = channelMapper.selectById(feedId);
      if (ch != null) {
        if (StringUtils.hasText(generatedSummary)) {
          ch.setAiSummary(generatedSummary);
        }
        ch.setAiTaggedAt(taggedAt);
        channelMapper.updateById(ch);
        return ch.getAiSummary();
      }
      return generatedSummary;
    }
    Playlist pl = playlistMapper.selectById(feedId);
    if (pl != null) {
      if (StringUtils.hasText(generatedSummary)) {
        pl.setAiSummary(generatedSummary);
      }
      pl.setAiTaggedAt(taggedAt);
      playlistMapper.updateById(pl);
      return pl.getAiSummary();
    }
    return generatedSummary;
  }

  private String extractJsonObject(String raw) {
    String trimmed = raw.trim();
    if (trimmed.startsWith("```")) {
      int firstNewline = trimmed.indexOf('\n');
      int lastFence = trimmed.lastIndexOf("```");
      if (firstNewline > 0 && lastFence > firstNewline) {
        trimmed = trimmed.substring(firstNewline + 1, lastFence).trim();
      }
    }
    int start = trimmed.indexOf('{');
    int end = trimmed.lastIndexOf('}');
    if (start >= 0 && end > start) {
      return trimmed.substring(start, end + 1);
    }
    return trimmed;
  }

  public record ClassificationOutput(List<String> tagSlugs, String summary, boolean valid) {
    public ClassificationOutput(List<String> tagSlugs, String summary) {
      this(tagSlugs, summary, true);
    }
  }
}
