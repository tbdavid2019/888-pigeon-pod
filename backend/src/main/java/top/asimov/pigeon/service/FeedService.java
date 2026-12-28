package top.asimov.pigeon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import top.asimov.pigeon.config.AppBaseUrlResolver;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.helper.BilibiliResolverHelper;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.Episode;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.Playlist;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.model.response.FeedConfigUpdateResult;
import top.asimov.pigeon.model.response.FeedPack;
import top.asimov.pigeon.model.response.FeedRefreshResult;
import top.asimov.pigeon.model.response.FeedSaveResult;

@Slf4j
@Service
public class FeedService {

  private final ChannelService channelService;
  private final PlaylistService playlistService;
  private final MessageSource messageSource;
  private final MediaService mediaService;
  private final ObjectMapper objectMapper;
  private final BilibiliResolverHelper bilibiliResolverHelper;
  private final AccountService accountService;
  private final AppBaseUrlResolver appBaseUrlResolver;
  private final SystemConfigService systemConfigService;
  private final FeedTagService feedTagService;

  public FeedService(ChannelService channelService, PlaylistService playlistService,
      MessageSource messageSource, MediaService mediaService, ObjectMapper objectMapper,
      BilibiliResolverHelper bilibiliResolverHelper, AccountService accountService,
      AppBaseUrlResolver appBaseUrlResolver, SystemConfigService systemConfigService,
      FeedTagService feedTagService) {
    this.channelService = channelService;
    this.playlistService = playlistService;
    this.messageSource = messageSource;
    this.mediaService = mediaService;
    this.objectMapper = objectMapper;
    this.bilibiliResolverHelper = bilibiliResolverHelper;
    this.accountService = accountService;
    this.appBaseUrlResolver = appBaseUrlResolver;
    this.systemConfigService = systemConfigService;
    this.feedTagService = feedTagService;
  }

  public FeedType resolveType(String rawType) {
    if (!StringUtils.hasText(rawType)) {
      throw new BusinessException(messageSource
          .getMessage("feed.type.invalid", new Object[]{rawType},
              LocaleContextHolder.getLocale()));
    }
    try {
      return FeedType.valueOf(rawType.toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(messageSource
          .getMessage("feed.type.invalid", new Object[]{rawType},
              LocaleContextHolder.getLocale()));
    }
  }

  public List<Feed> listAll() {
    List<Feed> result = new ArrayList<>();
    for (Feed feed : channelService.selectChannelList()) {
      fillCustomCoverUrl(feed);
      result.add(feed);
    }
    for (Feed feed : playlistService.selectPlaylistList()) {
      fillCustomCoverUrl(feed);
      result.add(feed);
    }
    if (feedTagService != null) {
      feedTagService.enrichFeedsWithTags(result);
    }
    return result;
  }

  public Feed detail(FeedType type, String id) {
    Feed feed = switch (type) {
      case CHANNEL -> channelService.channelDetail(id);
      case PLAYLIST -> playlistService.playlistDetail(id);
    };
    fillCustomCoverUrl(feed);
    if (feedTagService != null) {
      feedTagService.enrichFeedWithTags(feed);
    }
    return feed;
  }

  public String getSubscribeUrl(FeedType type, String id) {
    return switch (type) {
      case CHANNEL -> channelService.getChannelRssFeedUrl(id);
      case PLAYLIST -> playlistService.getPlaylistRssFeedUrl(id);
    };
  }

  public String getUnifiedSubscribeUrl() {
    String apiKey = accountService.getApiKey();
    if (ObjectUtils.isEmpty(apiKey)) {
      throw new BusinessException(
          messageSource.getMessage("channel.api.key.failed", null,
              LocaleContextHolder.getLocale()));
    }
    return appBaseUrlResolver.requireBaseUrl() + "/api/rss/all.xml?apikey=" + apiKey;
  }

  public Map<String, Object> getSubscribeInfo(FeedType type, String id) {
    Feed feed = detail(type, id);
    String publicUrl = switch (type) {
      case CHANNEL -> channelService.getChannelPublicRssFeedUrl(id);
      case PLAYLIST -> playlistService.getPlaylistPublicRssFeedUrl(id);
    };
    String privateUrl = getSubscribeUrl(type, id);
    top.asimov.pigeon.model.enums.RssAccessMode accessMode = feed == null
        ? top.asimov.pigeon.model.enums.RssAccessMode.INHERIT
        : top.asimov.pigeon.model.enums.RssAccessMode.resolve(feed.getAccessMode(), feed.getPublicLinkEnabled());
    boolean globalPublic = systemConfigService.isPublicRssEnabled();
    Map<String, Object> info = new HashMap<>();
    info.put("privateUrl", privateUrl);
    info.put("publicUrl", publicUrl);
    info.put("publicEnabled", accessMode == top.asimov.pigeon.model.enums.RssAccessMode.PUBLIC);
    info.put("accessMode", accessMode.name());
    info.put("effectivePublic", accessMode.isEffectivePublic(globalPublic));
    info.put("globalPublicRssEnabled", globalPublic);
    return info;
  }

  public Map<String, Object> getUnifiedSubscribeInfo() {
    top.asimov.pigeon.model.enums.RssAccessMode accessMode = systemConfigService.getUnifiedFeedAccessMode();
    boolean globalPublic = systemConfigService.isPublicRssEnabled();
    Map<String, Object> info = new HashMap<>();
    info.put("privateUrl", getUnifiedSubscribeUrl());
    info.put("publicUrl", appBaseUrlResolver.requireBaseUrl() + "/api/rss/all.xml");
    info.put("publicEnabled", accessMode == top.asimov.pigeon.model.enums.RssAccessMode.PUBLIC);
    info.put("accessMode", accessMode.name());
    info.put("effectivePublic", accessMode.isEffectivePublic(globalPublic));
    info.put("globalPublicRssEnabled", globalPublic);
    return info;
  }

  public Map<String, Object> updatePublicLink(FeedType type, String id, boolean enabled) {
    switch (type) {
      case CHANNEL -> channelService.updatePublicLinkEnabled(id, enabled);
      case PLAYLIST -> playlistService.updatePublicLinkEnabled(id, enabled);
    }
    return getSubscribeInfo(type, id);
  }

  public Map<String, Object> updateAccessMode(FeedType type, String id, String rawMode) {
    top.asimov.pigeon.model.enums.RssAccessMode mode =
        top.asimov.pigeon.model.enums.RssAccessMode.resolve(rawMode, null);
    switch (type) {
      case CHANNEL -> channelService.updateAccessMode(id, mode);
      case PLAYLIST -> playlistService.updateAccessMode(id, mode);
    }
    return getSubscribeInfo(type, id);
  }

  public Map<String, Object> updateUnifiedPublicLink(boolean enabled) {
    systemConfigService.updatePublicRssSettings(null, enabled);
    return getUnifiedSubscribeInfo();
  }

  public Map<String, Object> updateUnifiedAccessMode(String rawMode) {
    top.asimov.pigeon.model.enums.RssAccessMode mode =
        top.asimov.pigeon.model.enums.RssAccessMode.resolve(rawMode, null);
    systemConfigService.updateUnifiedAccessMode(mode);
    return getUnifiedSubscribeInfo();
  }

  public Map<String, Object> unifiedDetail() {
    SystemConfig config = systemConfigService.getCurrentConfig();
    Map<String, Object> detail = new HashMap<>();
    detail.put("id", "all");
    detail.put("type", "unified");
    detail.put("title", "All Episodes");
    detail.put("description", "Unified RSS feed for all completed episodes");
    detail.put("source", "PIGEON");
    detail.put("coverUrl", "/pigeonpod.svg");
    detail.put("autoDownloadEnabled", true);

    if (config != null) {
      top.asimov.pigeon.model.enums.RssAccessMode accessMode = systemConfigService.getUnifiedFeedAccessMode();
      detail.put("publicLinkEnabled", accessMode == top.asimov.pigeon.model.enums.RssAccessMode.PUBLIC);
      detail.put("accessMode", accessMode.name());
      detail.put("globalPublicRssEnabled", systemConfigService.isPublicRssEnabled());
      detail.put("llmEnabled", Boolean.TRUE.equals(config.getLlmEnabled()));
      if (StringUtils.hasText(config.getUnifiedFeedCustomTitle())) {
        detail.put("customTitle", config.getUnifiedFeedCustomTitle());
      }
      if (StringUtils.hasText(config.getUnifiedFeedLanguage())) {
        detail.put("language", config.getUnifiedFeedLanguage());
      }
      if (StringUtils.hasText(config.getUnifiedFeedCustomCoverExt())) {
        detail.put("customCoverExt", config.getUnifiedFeedCustomCoverExt());
        String customCoverUrl = "/media/feed/all/cover";
        if (config.getUnifiedFeedUpdatedAt() != null) {
          customCoverUrl += "?v=" + config.getUnifiedFeedUpdatedAt().toEpochSecond(java.time.ZoneOffset.UTC);
        }
        detail.put("customCoverUrl", customCoverUrl);
      }
    }
    return detail;
  }

  public FeedConfigUpdateResult updateUnifiedConfig(Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null ? Map.of() : payload;
    String customTitle = asText(safePayload.get("customTitle"));
    String language = asText(safePayload.get("language"));
    systemConfigService.updateUnifiedFeedAppearance(customTitle, language);
    return new FeedConfigUpdateResult(false, 0);
  }

  public void updateUnifiedCustomCover(MultipartFile file) throws IOException {
    SystemConfig config = systemConfigService.getCurrentConfig();
    if (config != null && StringUtils.hasText(config.getUnifiedFeedCustomCoverExt())) {
      mediaService.deleteFeedCover("all", config.getUnifiedFeedCustomCoverExt());
    }
    String newExtension = mediaService.saveFeedCover("all", file);
    systemConfigService.updateUnifiedFeedCustomCoverExt(newExtension);
  }

  public void clearUnifiedCustomCover() throws IOException {
    SystemConfig config = systemConfigService.getCurrentConfig();
    if (config != null && StringUtils.hasText(config.getUnifiedFeedCustomCoverExt())) {
      mediaService.deleteFeedCover("all", config.getUnifiedFeedCustomCoverExt());
      systemConfigService.updateUnifiedFeedCustomCoverExt(null);
    }
  }

  public List<Episode> fetchHistory(FeedType type, String id) {
    return switch (type) {
      case CHANNEL -> channelService.fetchChannelHistory(id);
      case PLAYLIST -> playlistService.fetchPlaylistHistory(id);
    };
  }

  public FeedConfigUpdateResult updateConfig(FeedType type, String id,
      Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null
        ? new java.util.HashMap<>() : new java.util.HashMap<>(payload);
    if (!safePayload.containsKey("accessMode") && !safePayload.containsKey("publicLinkEnabled")) {
      Feed existing = detail(type, id);
      if (existing != null) {
        if (StringUtils.hasText(existing.getAccessMode())) {
          safePayload.put("accessMode", existing.getAccessMode());
        }
        if (existing.getPublicLinkEnabled() != null) {
          safePayload.put("publicLinkEnabled", existing.getPublicLinkEnabled());
        }
      }
    }
    return switch (type) {
      case CHANNEL -> channelService.updateChannelConfig(id, objectMapper.convertValue(safePayload, Channel.class));
      case PLAYLIST -> playlistService.updatePlaylistConfig(id, objectMapper.convertValue(safePayload, Playlist.class));
    };
  }

  /**
   * Partial config update for agents/REST PATCH: merges only provided keys onto the existing
   * feed or unified configuration without resetting omitted fields.
   */
  @org.springframework.transaction.annotation.Transactional
  public Map<String, Object> patchConfig(String typeRaw, String id, Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null ? Map.of() : payload;
    if ("unified".equalsIgnoreCase(typeRaw) || "all".equalsIgnoreCase(id)) {
      SystemConfig current = systemConfigService.getCurrentConfig();
      String customTitle = safePayload.containsKey("customTitle")
          ? asText(safePayload.get("customTitle"))
          : (current != null ? current.getUnifiedFeedCustomTitle() : null);
      String language = safePayload.containsKey("language")
          ? asText(safePayload.get("language"))
          : (current != null ? current.getUnifiedFeedLanguage() : null);
      systemConfigService.updateUnifiedFeedAppearance(customTitle, language);
      if (safePayload.get("accessMode") instanceof String modeStr) {
        top.asimov.pigeon.model.enums.RssAccessMode mode =
            top.asimov.pigeon.model.enums.RssAccessMode.resolve(modeStr, null);
        systemConfigService.updateUnifiedAccessMode(mode);
      } else if (safePayload.get("publicLinkEnabled") instanceof Boolean enabled) {
        systemConfigService.updatePublicRssSettings(null, enabled);
      }
      return unifiedDetail();
    }

    FeedType type = resolveType(typeRaw);
    Feed existing = detail(type, id);
    @SuppressWarnings("unchecked")
    Map<String, Object> merged = objectMapper.convertValue(existing, Map.class);
    safePayload.forEach((key, value) -> {
      if (!"id".equals(key) && !"type".equals(key) && !"customCoverExt".equals(key)
          && !"tags".equals(key) && !"accessMode".equals(key) && !"publicLinkEnabled".equals(key)) {
        merged.put(key, value);
      }
    });
    updateConfig(type, id, merged);
    if (safePayload.containsKey("accessMode") && safePayload.get("accessMode") instanceof String modeStr) {
      top.asimov.pigeon.model.enums.RssAccessMode mode =
          top.asimov.pigeon.model.enums.RssAccessMode.resolve(modeStr, null);
      switch (type) {
        case CHANNEL -> channelService.updateAccessMode(id, mode);
        case PLAYLIST -> playlistService.updateAccessMode(id, mode);
      }
    } else if (safePayload.containsKey("publicLinkEnabled")
        && safePayload.get("publicLinkEnabled") instanceof Boolean enabled) {
      switch (type) {
        case CHANNEL -> channelService.updatePublicLinkEnabled(id, enabled);
        case PLAYLIST -> playlistService.updatePublicLinkEnabled(id, enabled);
      }
    }
    Feed updated = detail(type, id);
    @SuppressWarnings("unchecked")
    Map<String, Object> result = objectMapper.convertValue(updated, Map.class);
    return result;
  }

  public void updateCustomCover(FeedType type, String id, MultipartFile file) throws IOException {
    Feed feed = detail(type, id);
    if (feed == null) {
      throw new BusinessException("Feed not found");
    }
    mediaService.deleteFeedCover(id, feed.getCustomCoverExt());
    String newExtension = mediaService.saveFeedCover(id, file);
    switch (type) {
      case CHANNEL -> channelService.updateChannelCustomCoverExt(id, newExtension);
      case PLAYLIST -> playlistService.updatePlaylistCustomCoverExt(id, newExtension);
    }
  }

  public void clearCustomCover(FeedType type, String id) throws IOException {
    Feed feed = detail(type, id);
    if (feed == null) {
      throw new BusinessException("Feed not found");
    }
    if (StringUtils.hasText(feed.getCustomCoverExt())) {
      mediaService.deleteFeedCover(id, feed.getCustomCoverExt());
      switch (type) {
        case CHANNEL -> channelService.updateChannelCustomCoverExt(id, "");
        case PLAYLIST -> playlistService.updatePlaylistCustomCoverExt(id, "");
      }
    }
  }

  public FeedPack<? extends Feed> fetch(Map<String, String> payload) {
    String source = resolveSourceUrl(payload, "source");
    FeedType feedType = guessFeedType(source);
    return switch (feedType) {
      case CHANNEL -> channelService.fetchChannel(source);
      case PLAYLIST -> playlistService.fetchPlaylist(source);
    };
  }

  public FeedPack<? extends Feed> preview(FeedType type, Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null ? Map.of() : payload;
    return switch (type) {
      case CHANNEL -> channelService.previewChannel(objectMapper.convertValue(safePayload, Channel.class));
      case PLAYLIST -> playlistService.previewPlaylist(objectMapper.convertValue(safePayload, Playlist.class));
    };
  }

  private FeedType guessFeedType(String source) {
    if (bilibiliResolverHelper.isBilibiliInput(source)) {
      return bilibiliResolverHelper.isBilibiliPlaylistInput(source)
          ? FeedType.PLAYLIST
          : FeedType.CHANNEL;
    }
    String normalized = source == null ? "" : source.trim().toLowerCase();
    if (normalized.contains("youtu.be/") || normalized.contains("/shorts/")
        || (normalized.contains("watch?v=") && !normalized.contains("list="))) {
      return FeedType.PLAYLIST;
    }
    if (normalized.contains("list=") || normalized.contains("playlist")
        || normalized.startsWith("pl") || normalized.startsWith("uu")
        || normalized.startsWith("ol") || normalized.startsWith("ll")) {
      return FeedType.PLAYLIST;
    }
    return FeedType.CHANNEL;
  }

  public FeedSaveResult<? extends Feed> add(FeedType type, Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null ? Map.of() : payload;
    return switch (type) {
      case CHANNEL -> channelService.saveChannel(objectMapper.convertValue(safePayload, Channel.class));
      case PLAYLIST -> playlistService.savePlaylist(objectMapper.convertValue(safePayload, Playlist.class));
    };
  }

  public void delete(FeedType type, String id) {
    Feed feed = detail(type, id);
    if (feed != null && StringUtils.hasText(feed.getCustomCoverExt())) {
      try {
        mediaService.deleteFeedCover(id, feed.getCustomCoverExt());
      } catch (IOException e) {
        log.error("[feed] custom cover delete failed: feedId={}", id, e);
      }
    }
    switch (type) {
      case CHANNEL -> channelService.deleteChannel(id);
      case PLAYLIST -> playlistService.deletePlaylist(id);
    }
    if (feedTagService != null) {
      feedTagService.setFeedTags(type, id, List.of(), "MANUAL");
    }
  }

  public FeedRefreshResult refresh(FeedType type, String id) {
    return switch (type) {
      case CHANNEL -> channelService.refreshChannelById(id);
      case PLAYLIST -> playlistService.refreshPlaylistById(id);
    };
  }

  private String resolveSourceUrl(Map<String, ?> request, String fallbackKey) {
    String sourceUrl = asText(request == null ? null : request.get("originalUrl"));
    if (!StringUtils.hasText(sourceUrl)) {
      sourceUrl = asText(request == null ? null : request.get("sourceUrl"));
    }
    if (!StringUtils.hasText(sourceUrl)) {
      sourceUrl = asText(request == null ? null : request.get(fallbackKey));
    }
    if (!StringUtils.hasText(sourceUrl)) {
      throw new BusinessException(messageSource
          .getMessage("feed.source.url.missing", null,
              LocaleContextHolder.getLocale()));
    }
    return sourceUrl;
  }

  private String asText(Object value) {
    return value instanceof String ? (String) value : null;
  }

  private void fillCustomCoverUrl(Feed feed) {
    if (!StringUtils.hasText(feed.getCustomCoverExt())) {
      return;
    }
    String coverUrl = "/media/feed/" + feed.getId() + "/cover";
    if (feed.getLastUpdatedAt() != null) {
      coverUrl += "?v=" + feed.getLastUpdatedAt().toEpochSecond(java.time.ZoneOffset.UTC);
    }
    feed.setCustomCoverUrl(coverUrl);
  }
}
