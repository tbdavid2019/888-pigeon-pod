package top.asimov.pigeon.service;

import jakarta.servlet.http.HttpServletRequest;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.model.enums.RssAccessMode;

/**
 * Builds the unauthenticated public RSS feed directory shown on the login page.
 * Strictly returns ONLY feeds whose effective access policy is public (never exposing
 * private feeds, API keys, or administrative configuration).
 */
@Service
public class PublicFeedService {

  private final FeedService feedService;
  private final FeedBundleService feedBundleService;
  private final SystemConfigService systemConfigService;
  private final AgentDiscoveryService agentDiscoveryService;

  public PublicFeedService(FeedService feedService,
      FeedBundleService feedBundleService,
      SystemConfigService systemConfigService,
      AgentDiscoveryService agentDiscoveryService) {
    this.feedService = feedService;
    this.feedBundleService = feedBundleService;
    this.systemConfigService = systemConfigService;
    this.agentDiscoveryService = agentDiscoveryService;
  }

  public Map<String, Object> listPublicFeeds(HttpServletRequest request) {
    boolean globalPublic = systemConfigService.isPublicRssEnabled();
    String baseUrl = agentDiscoveryService.resolveBaseUrl(request);
    List<Map<String, Object>> items = new ArrayList<>();

    // 1. Unified feed ("All Episodes") if effective access is public
    RssAccessMode unifiedMode = systemConfigService.getUnifiedFeedAccessMode();
    if (unifiedMode != null && unifiedMode.isEffectivePublic(globalPublic)) {
      SystemConfig cfg = systemConfigService.getCurrentConfig();
      String title = cfg != null && StringUtils.hasText(cfg.getUnifiedFeedCustomTitle())
          ? cfg.getUnifiedFeedCustomTitle().trim()
          : "All Episodes";
      String coverUrl = "/pigeonpod.svg";
      if (cfg != null && StringUtils.hasText(cfg.getUnifiedFeedCustomCoverExt())) {
        coverUrl = "/media/feed/all/cover";
        if (cfg.getUnifiedFeedUpdatedAt() != null) {
          coverUrl += "?v=" + cfg.getUnifiedFeedUpdatedAt().toEpochSecond(ZoneOffset.UTC);
        }
      }
      String rssPath = "/api/rss/all.xml";
      Map<String, Object> unified = new LinkedHashMap<>();
      unified.put("id", "all");
      unified.put("type", "UNIFIED");
      unified.put("source", "PIGEON");
      unified.put("title", title);
      unified.put("description", "Unified RSS feed containing all completed episodes.");
      unified.put("coverUrl", coverUrl);
      unified.put("rssPath", rssPath);
      unified.put("rssUrl", baseUrl + rssPath);
      unified.put("accessMode", unifiedMode.name());
      unified.put("tags", List.of());
      items.add(unified);
    }

    // 2. Public bundles
    List<FeedBundle> bundles = feedBundleService.listBundles();
    if (bundles != null) {
      for (FeedBundle bundle : bundles) {
        RssAccessMode mode = feedBundleService.resolveAccessMode(bundle);
        if (!mode.isEffectivePublic(globalPublic)) {
          continue;
        }
        String identifier = StringUtils.hasText(bundle.getSlug())
            ? bundle.getSlug().trim() : bundle.getId();
        String rssPath = "/api/rss/bundle/" + identifier + ".xml";
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", bundle.getId());
        entry.put("slug", bundle.getSlug());
        entry.put("type", "BUNDLE");
        entry.put("source", "PIGEON");
        entry.put("title", bundle.getTitle());
        entry.put("description", bundle.getDescription());
        entry.put("coverUrl", StringUtils.hasText(bundle.getCustomCoverUrl())
            ? bundle.getCustomCoverUrl() : "/pigeonpod.svg");
        entry.put("rssPath", rssPath);
        entry.put("rssUrl", baseUrl + rssPath);
        entry.put("accessMode", mode.name());
        entry.put("matchedFeedCount", bundle.getMatchedFeedCount());
        entry.put("tags", List.of());
        entry.put("updatedAt", bundle.getUpdatedAt());
        items.add(entry);
      }
    }

    // 3. Public channels & playlists
    List<Feed> feeds = feedService.listAll();
    if (feeds != null) {
      for (Feed feed : feeds) {
        RssAccessMode mode = RssAccessMode.resolve(feed.getAccessMode(), feed.getPublicLinkEnabled());
        if (!mode.isEffectivePublic(globalPublic)) {
          continue;
        }
        FeedType type = feed.getType() != null ? feed.getType() : FeedType.CHANNEL;
        String rssPath = type == FeedType.PLAYLIST
            ? "/api/rss/playlist/" + feed.getId() + ".xml"
            : "/api/rss/" + feed.getId() + ".xml";
        String title = StringUtils.hasText(feed.getCustomTitle())
            ? feed.getCustomTitle().trim() : feed.getTitle();
        String desc = StringUtils.hasText(feed.getAiSummary())
            ? feed.getAiSummary().trim() : feed.getDescription();
        String cover = StringUtils.hasText(feed.getCustomCoverUrl())
            ? feed.getCustomCoverUrl() : feed.getCoverUrl();

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", feed.getId());
        entry.put("type", type.name());
        entry.put("source", StringUtils.hasText(feed.getSource()) ? feed.getSource() : "YOUTUBE");
        entry.put("title", title);
        entry.put("description", desc);
        entry.put("coverUrl", cover);
        entry.put("rssPath", rssPath);
        entry.put("rssUrl", baseUrl + rssPath);
        entry.put("accessMode", mode.name());
        entry.put("tags", toSafeTags(feed.getTags()));
        entry.put("updatedAt", feed.getLastUpdatedAt());
        items.add(entry);
      }
    }

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("globalPublicRssEnabled", globalPublic);
    response.put("count", items.size());
    response.put("feeds", items);
    return response;
  }

  private List<Map<String, Object>> toSafeTags(List<FeedTag> tags) {
    if (tags == null || tags.isEmpty()) {
      return List.of();
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (FeedTag tag : tags) {
      if (tag == null || !StringUtils.hasText(tag.getName())) {
        continue;
      }
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("id", tag.getId());
      item.put("slug", tag.getSlug());
      item.put("name", tag.getName());
      item.put("color", tag.getColor());
      out.add(item);
    }
    return out;
  }
}
