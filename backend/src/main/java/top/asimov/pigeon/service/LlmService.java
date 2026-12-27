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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
 * OpenAI-compatible LLM integration for closed-vocabulary feed classification and concise summaries.
 */
@Slf4j
@Service
public class LlmService {

  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

  private final SystemConfigService systemConfigService;
  private final FeedTagService feedTagService;
  private final ChannelMapper channelMapper;
  private final PlaylistMapper playlistMapper;
  private final EpisodeMapper episodeMapper;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public LlmService(
      SystemConfigService systemConfigService,
      FeedTagService feedTagService,
      ChannelMapper channelMapper,
      PlaylistMapper playlistMapper,
      EpisodeMapper episodeMapper,
      ObjectMapper objectMapper) {
    this.systemConfigService = systemConfigService;
    this.feedTagService = feedTagService;
    this.channelMapper = channelMapper;
    this.playlistMapper = playlistMapper;
    this.episodeMapper = episodeMapper;
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build();
  }

  public Map<String, Object> testConnection(String baseUrlOverride, String apiKeyOverride,
      String modelOverride) {
    SystemConfig cfg = systemConfigService.getCurrentConfig();
    String baseUrl = StringUtils.hasText(baseUrlOverride) ? baseUrlOverride.trim() : cfg.getLlmBaseUrl();
    String apiKey = StringUtils.hasText(apiKeyOverride) ? apiKeyOverride.trim() : cfg.getLlmApiKey();
    String model = StringUtils.hasText(modelOverride) ? modelOverride.trim() : cfg.getLlmModel();

    if (!StringUtils.hasText(baseUrl) || !StringUtils.hasText(model)) {
      throw new BusinessException("LLM Base URL and Model are required");
    }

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

  @Transactional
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

    List<FeedTag> assignedTags = generateTags
        ? feedTagService.setFeedTags(feedType, feedId, parsed.tagSlugs(), "LLM")
        : feedTagService.getTagsForFeed(feedType, feedId);

    String summaryText = generateSummary && StringUtils.hasText(parsed.summary())
        ? parsed.summary().trim()
        : feed.getAiSummary();

    LocalDateTime now = LocalDateTime.now();
    persistFeedAiMetadata(feedType, feedId, summaryText, now);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("feedType", feedType.name());
    result.put("feedId", feedId);
    result.put("tags", assignedTags);
    result.put("aiSummary", summaryText);
    result.put("aiTaggedAt", now);
    return result;
  }

  @Transactional
  public Map<String, Object> batchAnalyzeFeeds(boolean onlyUntagged) {
    SystemConfig cfg = ensureLlmReady();
    boolean genTags = true;
    boolean genSummary = Boolean.TRUE.equals(cfg.getLlmAutoSummaryEnabled());

    List<Channel> channels = channelMapper.selectList(null);
    List<Playlist> playlists = playlistMapper.selectList(null);

    int processed = 0;
    int skipped = 0;
    int failed = 0;

    if (channels != null) {
      for (Channel ch : channels) {
        if (onlyUntagged && ch.getAiTaggedAt() != null) {
          skipped++;
          continue;
        }
        try {
          analyzeFeed(FeedType.CHANNEL, ch.getId(), genTags, genSummary);
          processed++;
        } catch (Exception e) {
          log.warn("[llm] batch analyze channel {} failed: {}", ch.getId(), e.getMessage());
          failed++;
        }
      }
    }

    if (playlists != null) {
      for (Playlist pl : playlists) {
        if (onlyUntagged && pl.getAiTaggedAt() != null) {
          skipped++;
          continue;
        }
        try {
          analyzeFeed(FeedType.PLAYLIST, pl.getId(), genTags, genSummary);
          processed++;
        } catch (Exception e) {
          log.warn("[llm] batch analyze playlist {} failed: {}", pl.getId(), e.getMessage());
          failed++;
        }
      }
    }

    return Map.of(
        "processed", processed,
        "skipped", skipped,
        "failed", failed);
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
      return new ClassificationOutput(List.of(), "");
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

    try {
      JsonNode root = objectMapper.readTree(jsonText);
      JsonNode tagsNode = root.has("tagSlugs") ? root.get("tagSlugs") : root.get("tags");
      if (tagsNode != null && tagsNode.isArray()) {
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

    return new ClassificationOutput(new ArrayList<>(matchedSlugs), summary);
  }

  public static String resolveChatCompletionsUrl(String rawBaseUrl) {
    String base = rawBaseUrl == null ? "" : rawBaseUrl.trim().replaceAll("/+$", "");
    if (base.endsWith("/chat/completions")) {
      return base;
    }
    if (base.endsWith("/v1") || base.matches(".*/v\\d+$")) {
      return base + "/chat/completions";
    }
    return base + "/v1/chat/completions";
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

  private void persistFeedAiMetadata(FeedType feedType, String feedId, String summaryText,
      LocalDateTime taggedAt) {
    if (feedType == FeedType.CHANNEL) {
      Channel ch = channelMapper.selectById(feedId);
      if (ch != null) {
        ch.setAiSummary(summaryText);
        ch.setAiTaggedAt(taggedAt);
        channelMapper.updateById(ch);
      }
      return;
    }
    Playlist pl = playlistMapper.selectById(feedId);
    if (pl != null) {
      pl.setAiSummary(summaryText);
      pl.setAiTaggedAt(taggedAt);
      playlistMapper.updateById(pl);
    }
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

  public record ClassificationOutput(List<String> tagSlugs, String summary) {}
}
