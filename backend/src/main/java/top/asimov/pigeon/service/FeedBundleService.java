package top.asimov.pigeon.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import top.asimov.pigeon.config.AppBaseUrlResolver;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.ChannelMapper;
import top.asimov.pigeon.mapper.EpisodeMapper;
import top.asimov.pigeon.mapper.FeedBundleMapper;
import top.asimov.pigeon.mapper.PlaylistMapper;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.Episode;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.Playlist;
import top.asimov.pigeon.model.enums.DownloadType;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.model.enums.RssAccessMode;

@Slf4j
@Service
public class FeedBundleService {

  private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-_]{1,63}$");
  private static final int MAX_EPISODES_LIMIT = 2000;

  private final FeedBundleMapper feedBundleMapper;
  private final ChannelMapper channelMapper;
  private final PlaylistMapper playlistMapper;
  private final EpisodeMapper episodeMapper;
  private final SystemConfigService systemConfigService;
  private final AccountService accountService;
  private final AppBaseUrlResolver appBaseUrlResolver;
  private final MediaService mediaService;
  private final FeedTagService feedTagService;

  public FeedBundleService(
      FeedBundleMapper feedBundleMapper,
      ChannelMapper channelMapper,
      PlaylistMapper playlistMapper,
      EpisodeMapper episodeMapper,
      SystemConfigService systemConfigService,
      AccountService accountService,
      AppBaseUrlResolver appBaseUrlResolver,
      MediaService mediaService) {
    this(feedBundleMapper, channelMapper, playlistMapper, episodeMapper,
        systemConfigService, accountService, appBaseUrlResolver, mediaService, null);
  }

  @org.springframework.beans.factory.annotation.Autowired
  public FeedBundleService(
      FeedBundleMapper feedBundleMapper,
      ChannelMapper channelMapper,
      PlaylistMapper playlistMapper,
      EpisodeMapper episodeMapper,
      SystemConfigService systemConfigService,
      AccountService accountService,
      AppBaseUrlResolver appBaseUrlResolver,
      MediaService mediaService,
      FeedTagService feedTagService) {
    this.feedBundleMapper = feedBundleMapper;
    this.channelMapper = channelMapper;
    this.playlistMapper = playlistMapper;
    this.episodeMapper = episodeMapper;
    this.systemConfigService = systemConfigService;
    this.accountService = accountService;
    this.appBaseUrlResolver = appBaseUrlResolver;
    this.mediaService = mediaService;
    this.feedTagService = feedTagService;
  }

  public List<FeedBundle> listBundles() {
    LambdaQueryWrapper<FeedBundle> wrapper = new LambdaQueryWrapper<>();
    wrapper.orderByDesc(FeedBundle::getUpdatedAt).orderByDesc(FeedBundle::getCreatedAt);
    List<FeedBundle> bundles = feedBundleMapper.selectList(wrapper);
    if (bundles == null || bundles.isEmpty()) {
      return Collections.emptyList();
    }
    List<Feed> allFeeds = loadAllSubscribedFeeds();
    for (FeedBundle bundle : bundles) {
      enrichBundle(bundle, allFeeds, false);
    }
    return bundles;
  }

  public FeedBundle getBundle(String id) {
    FeedBundle bundle = feedBundleMapper.selectById(id);
    if (bundle == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    enrichBundle(bundle, loadAllSubscribedFeeds(), true);
    return bundle;
  }

  public FeedBundle findByIdOrSlug(String identifier) {
    if (!StringUtils.hasText(identifier)) {
      return null;
    }
    String key = identifier.trim();
    FeedBundle byId = feedBundleMapper.selectById(key);
    if (byId != null) {
      return byId;
    }
    LambdaQueryWrapper<FeedBundle> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(FeedBundle::getSlug, key.toLowerCase(Locale.ROOT));
    return feedBundleMapper.selectOne(wrapper);
  }

  @Transactional
  public FeedBundle createBundle(FeedBundle input) {
    FeedBundle bundle = normalizeBundleInput(input, null);
    bundle.setId(generateBundleId());
    LocalDateTime now = LocalDateTime.now();
    bundle.setCreatedAt(now);
    bundle.setUpdatedAt(now);
    feedBundleMapper.insert(bundle);
    enrichBundle(bundle, loadAllSubscribedFeeds(), true);
    return bundle;
  }

  @Transactional
  public FeedBundle updateBundle(String id, FeedBundle input) {
    FeedBundle existing = feedBundleMapper.selectById(id);
    if (existing == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    FeedBundle updated = normalizeBundleInput(input, existing);
    updated.setId(existing.getId());
    updated.setCreatedAt(existing.getCreatedAt() != null ? existing.getCreatedAt() : LocalDateTime.now());
    updated.setUpdatedAt(LocalDateTime.now());
    updated.setCustomCoverExt(existing.getCustomCoverExt());
    feedBundleMapper.updateById(updated);
    enrichBundle(updated, loadAllSubscribedFeeds(), true);
    return updated;
  }

  @Transactional
  public void deleteBundle(String id) {
    FeedBundle existing = feedBundleMapper.selectById(id);
    if (existing == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    if (StringUtils.hasText(existing.getCustomCoverExt())) {
      try {
        mediaService.deleteFeedCover(coverFeedId(id), existing.getCustomCoverExt());
      } catch (IOException e) {
        log.warn("[bundle] failed to delete cover for bundle {}: {}", id, e.getMessage());
      }
    }
    feedBundleMapper.deleteById(id);
  }

  public Map<String, Object> previewMatches(FeedBundle candidate) {
    FeedBundle normalized = candidate == null ? new FeedBundle() : candidate;
    normalized.setMode(normalizeMode(normalized.getMode()));
    List<Feed> matched = resolveMatchedFeeds(normalized, loadAllSubscribedFeeds());
    List<Map<String, Object>> items = new ArrayList<>();
    for (Feed feed : matched) {
      Map<String, Object> item = new HashMap<>();
      item.put("key", buildFeedKey(feed));
      item.put("id", feed.getId());
      item.put("type", feed.getType().name());
      item.put("source", StringUtils.hasText(feed.getSource()) ? feed.getSource() : "YOUTUBE");
      item.put("title", StringUtils.hasText(feed.getCustomTitle()) ? feed.getCustomTitle() : feed.getTitle());
      item.put("downloadType", feed.getDownloadType() != null ? feed.getDownloadType().name() : DownloadType.AUDIO.name());
      item.put("autoDownloadEnabled", !Boolean.FALSE.equals(feed.getAutoDownloadEnabled()));
      items.add(item);
    }
    Map<String, Object> result = new HashMap<>();
    result.put("count", items.size());
    result.put("feeds", items);
    return result;
  }

  public List<Feed> resolveMatchedFeeds(FeedBundle bundle) {
    return resolveMatchedFeeds(bundle, loadAllSubscribedFeeds());
  }

  public List<Feed> resolveMatchedFeeds(FeedBundle bundle, List<Feed> allFeeds) {
    if (bundle == null || allFeeds == null || allFeeds.isEmpty()) {
      return Collections.emptyList();
    }
    String mode = normalizeMode(bundle.getMode());
    Set<String> includeSet = parseTokenSet(bundle.getIncludeFeedKeys(), true);
    Set<String> excludeSet = parseTokenSet(bundle.getExcludeFeedKeys(), true);
    Map<String, List<FeedTag>> tagsMap = feedTagService != null
        ? feedTagService.getTagsMapForFeeds(allFeeds)
        : Collections.emptyMap();

    List<Feed> matched = new ArrayList<>();
    for (Feed feed : allFeeds) {
      if (feed.getTags() == null && !tagsMap.isEmpty()) {
        String key = FeedTagService.mappingKey(
            feed.getType() != null ? feed.getType().name() : "CHANNEL", feed.getId());
        feed.setTags(tagsMap.getOrDefault(key, Collections.emptyList()));
      }
      String canonicalKey = buildFeedKey(feed).toLowerCase(Locale.ROOT);
      String rawId = feed.getId() == null ? "" : feed.getId().trim().toLowerCase(Locale.ROOT);
      boolean explicitlyIncluded = includeSet.contains(canonicalKey) || includeSet.contains(rawId);
      boolean explicitlyExcluded = excludeSet.contains(canonicalKey) || excludeSet.contains(rawId);

      boolean select = switch (mode) {
        case FeedBundle.MODE_MANUAL -> explicitlyIncluded && !explicitlyExcluded;
        case FeedBundle.MODE_AUTO -> matchesRules(feed, bundle);
        case FeedBundle.MODE_HYBRID -> (matchesRules(feed, bundle) || explicitlyIncluded) && !explicitlyExcluded;
        default -> matchesRules(feed, bundle);
      };
      if (select) {
        matched.add(feed);
      }
    }
    return matched;
  }

  public boolean matchesRules(Feed feed, FeedBundle bundle) {
    if (feed == null || bundle == null) {
      return false;
    }

    if (Boolean.TRUE.equals(bundle.getRuleAutoDownloadOnly())
        && Boolean.FALSE.equals(feed.getAutoDownloadEnabled())) {
      return false;
    }

    Set<String> sources = parseTokenSet(bundle.getRuleSources(), true);
    if (!sources.isEmpty()) {
      String feedSource = StringUtils.hasText(feed.getSource())
          ? feed.getSource().trim().toLowerCase(Locale.ROOT)
          : "youtube";
      if (!sources.contains(feedSource)) {
        return false;
      }
    }

    Set<String> feedTypes = parseTokenSet(bundle.getRuleFeedTypes(), true);
    if (!feedTypes.isEmpty()) {
      String typeName = feed.getType() != null ? feed.getType().name().toLowerCase(Locale.ROOT) : "channel";
      if (!feedTypes.contains(typeName)) {
        return false;
      }
    }

    Set<String> downloadTypes = parseTokenSet(bundle.getRuleDownloadTypes(), true);
    if (!downloadTypes.isEmpty()) {
      String dlType = feed.getDownloadType() != null
          ? feed.getDownloadType().name().toLowerCase(Locale.ROOT)
          : DownloadType.AUDIO.name().toLowerCase(Locale.ROOT);
      if (!downloadTypes.contains(dlType)) {
        return false;
      }
    }

    Set<String> languages = parseTokenSet(bundle.getRuleLanguages(), true);
    if (!languages.isEmpty()) {
      String lang = StringUtils.hasText(feed.getLanguage())
          ? feed.getLanguage().trim().toLowerCase(Locale.ROOT)
          : "";
      if (!StringUtils.hasText(lang) || !languages.contains(lang)) {
        return false;
      }
    }

    String titleTarget = ((StringUtils.hasText(feed.getCustomTitle()) ? feed.getCustomTitle() : "")
        + " "
        + (StringUtils.hasText(feed.getTitle()) ? feed.getTitle() : ""))
        .toLowerCase(Locale.ROOT)
        .trim();

    List<String> includeKeywords = parseOrderedTokens(bundle.getRuleTitleInclude(), true);
    if (!includeKeywords.isEmpty()) {
      boolean anyMatch = false;
      for (String kw : includeKeywords) {
        if (titleTarget.contains(kw)) {
          anyMatch = true;
          break;
        }
      }
      if (!anyMatch) {
        return false;
      }
    }

    List<String> excludeKeywords = parseOrderedTokens(bundle.getRuleTitleExclude(), true);
    for (String kw : excludeKeywords) {
      if (titleTarget.contains(kw)) {
        return false;
      }
    }

    Set<String> ruleTags = parseTokenSet(bundle.getRuleTagIds(), true);
    if (!ruleTags.isEmpty()) {
      List<FeedTag> feedTags = feed.getTags();
      boolean anyTagMatched = false;
      if (feedTags != null) {
        for (FeedTag tag : feedTags) {
          String tid = tag.getId() == null ? "" : tag.getId().trim().toLowerCase(Locale.ROOT);
          String tslug = tag.getSlug() == null ? "" : tag.getSlug().trim().toLowerCase(Locale.ROOT);
          if (ruleTags.contains(tid) || ruleTags.contains(tslug)) {
            anyTagMatched = true;
            break;
          }
        }
      }
      if (!anyTagMatched) {
        return false;
      }
    }

    return true;
  }

  public List<Episode> getCompletedEpisodesForBundle(FeedBundle bundle) {
    if (bundle == null) {
      return Collections.emptyList();
    }
    List<Feed> matchedFeeds = resolveMatchedFeeds(bundle);
    List<String> channelIds = new ArrayList<>();
    List<String> playlistIds = new ArrayList<>();
    partitionFeedIds(matchedFeeds, channelIds, playlistIds);
    if (channelIds.isEmpty() && playlistIds.isEmpty()) {
      return Collections.emptyList();
    }
    int limit = normalizeMaxEpisodes(bundle.getMaxEpisodes());
    return episodeMapper.selectCompletedEpisodesForBundle(
        channelIds, playlistIds, null, "newest", 0, limit);
  }

  public Page<Episode> bundleEpisodePage(String bundleId, Page<Episode> page, String search, String sort) {
    FeedBundle bundle = getBundle(bundleId);
    List<Feed> matchedFeeds = resolveMatchedFeeds(bundle);
    List<String> channelIds = new ArrayList<>();
    List<String> playlistIds = new ArrayList<>();
    partitionFeedIds(matchedFeeds, channelIds, playlistIds);
    if (channelIds.isEmpty() && playlistIds.isEmpty()) {
      page.setTotal(0);
      page.setRecords(Collections.emptyList());
      return page;
    }

    String cleanSearch = StringUtils.hasText(search) ? search.trim() : null;
    long total = episodeMapper.countCompletedEpisodesForBundle(channelIds, playlistIds, cleanSearch);
    page.setTotal(total);
    if (total == 0) {
      page.setRecords(Collections.emptyList());
      return page;
    }
    long size = Math.max(1, page.getSize());
    long current = Math.max(1, page.getCurrent());
    long offset = (current - 1) * size;
    List<Episode> records = episodeMapper.selectCompletedEpisodesForBundle(
        channelIds, playlistIds, cleanSearch, sort, offset, size);
    page.setRecords(records);
    return page;
  }

  public RssAccessMode resolveAccessMode(FeedBundle bundle) {
    if (bundle == null) {
      return RssAccessMode.INHERIT;
    }
    return RssAccessMode.resolve(bundle.getAccessMode(), null);
  }

  public Map<String, Object> getSubscribeInfo(String id) {
    FeedBundle bundle = getBundle(id);
    String rssPathIdentifier = StringUtils.hasText(bundle.getSlug()) ? bundle.getSlug() : bundle.getId();
    String baseUrl = appBaseUrlResolver.requireBaseUrl();
    String publicUrl = baseUrl + "/api/rss/bundle/" + rssPathIdentifier + ".xml";
    String apiKey = accountService.getApiKey();
    if (ObjectUtils.isEmpty(apiKey)) {
      throw new BusinessException("API key is not configured");
    }
    String privateUrl = publicUrl + "?apikey=" + apiKey;

    RssAccessMode accessMode = resolveAccessMode(bundle);
    boolean globalPublic = systemConfigService.isPublicRssEnabled();

    Map<String, Object> info = new HashMap<>();
    info.put("privateUrl", privateUrl);
    info.put("publicUrl", publicUrl);
    info.put("publicEnabled", accessMode == RssAccessMode.PUBLIC);
    info.put("accessMode", accessMode.name());
    info.put("effectivePublic", accessMode.isEffectivePublic(globalPublic));
    info.put("globalPublicRssEnabled", globalPublic);
    return info;
  }

  @Transactional
  public Map<String, Object> updateAccessMode(String id, RssAccessMode accessMode) {
    FeedBundle bundle = feedBundleMapper.selectById(id);
    if (bundle == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    RssAccessMode resolved = accessMode != null ? accessMode : RssAccessMode.INHERIT;
    bundle.setAccessMode(resolved.name());
    bundle.setUpdatedAt(LocalDateTime.now());
    feedBundleMapper.updateById(bundle);
    return getSubscribeInfo(id);
  }

  @Transactional
  public void updateCustomCover(String id, MultipartFile file) throws IOException {
    FeedBundle bundle = feedBundleMapper.selectById(id);
    if (bundle == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    if (StringUtils.hasText(bundle.getCustomCoverExt())) {
      mediaService.deleteFeedCover(coverFeedId(id), bundle.getCustomCoverExt());
    }
    String ext = mediaService.saveFeedCover(coverFeedId(id), file);
    bundle.setCustomCoverExt(ext);
    bundle.setUpdatedAt(LocalDateTime.now());
    feedBundleMapper.updateById(bundle);
  }

  @Transactional
  public void clearCustomCover(String id) throws IOException {
    FeedBundle bundle = feedBundleMapper.selectById(id);
    if (bundle == null) {
      throw new BusinessException("Bundle not found: " + id);
    }
    if (StringUtils.hasText(bundle.getCustomCoverExt())) {
      mediaService.deleteFeedCover(coverFeedId(id), bundle.getCustomCoverExt());
      bundle.setCustomCoverExt(null);
      bundle.setUpdatedAt(LocalDateTime.now());
      feedBundleMapper.updateById(bundle);
    }
  }

  public static String coverFeedId(String bundleId) {
    return "bundle-" + bundleId;
  }

  public static String buildFeedKey(Feed feed) {
    String typeName = feed.getType() != null ? feed.getType().name() : FeedType.CHANNEL.name();
    return typeName + ":" + feed.getId();
  }

  private List<Feed> loadAllSubscribedFeeds() {
    List<Feed> result = new ArrayList<>();
    List<Channel> channels = channelMapper.selectList(null);
    if (channels != null) {
      result.addAll(channels);
    }
    List<Playlist> playlists = playlistMapper.selectList(null);
    if (playlists != null) {
      result.addAll(playlists);
    }
    return result;
  }

  private void enrichBundle(FeedBundle bundle, List<Feed> allFeeds, boolean includeMatchedDetails) {
    if (bundle == null) {
      return;
    }
    if (StringUtils.hasText(bundle.getCustomCoverExt())) {
      String url = "/media/feed/" + coverFeedId(bundle.getId()) + "/cover";
      if (bundle.getUpdatedAt() != null) {
        url += "?v=" + bundle.getUpdatedAt().toEpochSecond(ZoneOffset.UTC);
      }
      bundle.setCustomCoverUrl(url);
    }
    List<Feed> matched = resolveMatchedFeeds(bundle, allFeeds);
    bundle.setMatchedFeedCount(matched.size());
    if (includeMatchedDetails) {
      bundle.setMatchedFeedKeys(matched.stream().map(FeedBundleService::buildFeedKey).toList());
      bundle.setMatchedFeedTitles(matched.stream()
          .map(f -> StringUtils.hasText(f.getCustomTitle()) ? f.getCustomTitle() : f.getTitle())
          .toList());
    }
  }

  private void partitionFeedIds(List<Feed> feeds, List<String> channelIds, List<String> playlistIds) {
    for (Feed feed : feeds) {
      if (feed.getType() == FeedType.PLAYLIST) {
        playlistIds.add(feed.getId());
      } else {
        channelIds.add(feed.getId());
      }
    }
  }

  private FeedBundle normalizeBundleInput(FeedBundle input, FeedBundle existing) {
    if (input == null || !StringUtils.hasText(input.getTitle())) {
      throw new BusinessException("Bundle title cannot be empty");
    }
    String slug = null;
    if (StringUtils.hasText(input.getSlug())) {
      slug = input.getSlug().trim().toLowerCase(Locale.ROOT);
      if (!SLUG_PATTERN.matcher(slug).matches()) {
        throw new BusinessException(
            "Slug must be 2-64 characters containing only lowercase letters, numbers, '-' or '_'");
      }
      FeedBundle collision = feedBundleMapper.selectOne(
          new LambdaQueryWrapper<FeedBundle>().eq(FeedBundle::getSlug, slug));
      if (collision != null && (existing == null || !Objects.equals(collision.getId(), existing.getId()))) {
        throw new BusinessException("Slug is already used by another bundle: " + slug);
      }
    }

    String rawMode = StringUtils.hasText(input.getAccessMode())
        ? input.getAccessMode()
        : (existing != null ? existing.getAccessMode() : null);
    RssAccessMode accessMode = RssAccessMode.resolve(rawMode, null);
    return FeedBundle.builder()
        .title(input.getTitle().trim())
        .slug(slug)
        .description(StringUtils.hasText(input.getDescription()) ? input.getDescription().trim() : null)
        .language(StringUtils.hasText(input.getLanguage()) ? input.getLanguage().trim() : null)
        .mode(normalizeMode(input.getMode()))
        .ruleSources(normalizeCsv(input.getRuleSources(), true))
        .ruleFeedTypes(normalizeCsv(input.getRuleFeedTypes(), true))
        .ruleDownloadTypes(normalizeCsv(input.getRuleDownloadTypes(), true))
        .ruleLanguages(normalizeCsv(input.getRuleLanguages(), false))
        .ruleTitleInclude(normalizeCsv(input.getRuleTitleInclude(), false))
        .ruleTitleExclude(normalizeCsv(input.getRuleTitleExclude(), false))
        .ruleTagIds(normalizeCsv(input.getRuleTagIds(), false))
        .ruleAutoDownloadOnly(Boolean.TRUE.equals(input.getRuleAutoDownloadOnly()))
        .includeFeedKeys(normalizeCsv(input.getIncludeFeedKeys(), false))
        .excludeFeedKeys(normalizeCsv(input.getExcludeFeedKeys(), false))
        .maxEpisodes(normalizeMaxEpisodes(input.getMaxEpisodes()))
        .accessMode(accessMode.name())
        .build();
  }

  private static String normalizeMode(String rawMode) {
    if (!StringUtils.hasText(rawMode)) {
      return FeedBundle.MODE_AUTO;
    }
    String upper = rawMode.trim().toUpperCase(Locale.ROOT);
    return switch (upper) {
      case FeedBundle.MODE_MANUAL, FeedBundle.MODE_AUTO, FeedBundle.MODE_HYBRID -> upper;
      default -> FeedBundle.MODE_AUTO;
    };
  }

  private static int normalizeMaxEpisodes(Integer maxEpisodes) {
    if (maxEpisodes == null || maxEpisodes <= 0) {
      return FeedBundle.DEFAULT_MAX_EPISODES;
    }
    return Math.min(MAX_EPISODES_LIMIT, maxEpisodes);
  }

  private static String normalizeCsv(String raw, boolean upperCase) {
    List<String> tokens = parseOrderedTokens(raw, false);
    if (tokens.isEmpty()) {
      return null;
    }
    Set<String> deduped = new LinkedHashSet<>();
    for (String token : tokens) {
      deduped.add(upperCase ? token.toUpperCase(Locale.ROOT) : token);
    }
    return String.join(",", deduped);
  }

  private static Set<String> parseTokenSet(String raw, boolean lowerCase) {
    List<String> list = parseOrderedTokens(raw, lowerCase);
    return list.isEmpty() ? Collections.emptySet() : new LinkedHashSet<>(list);
  }

  private static List<String> parseOrderedTokens(String raw, boolean lowerCase) {
    if (!StringUtils.hasText(raw)) {
      return Collections.emptyList();
    }
    return Arrays.stream(raw.split("[,\\n]"))
        .map(String::trim)
        .filter(StringUtils::hasText)
        .map(t -> lowerCase ? t.toLowerCase(Locale.ROOT) : t)
        .toList();
  }

  private String generateBundleId() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
  }
}
