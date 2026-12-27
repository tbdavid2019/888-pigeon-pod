package top.asimov.pigeon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import top.asimov.pigeon.config.AppBaseUrlResolver;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.ChannelMapper;
import top.asimov.pigeon.mapper.EpisodeMapper;
import top.asimov.pigeon.mapper.FeedBundleMapper;
import top.asimov.pigeon.mapper.PlaylistMapper;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.Playlist;
import top.asimov.pigeon.model.enums.DownloadType;
import top.asimov.pigeon.model.enums.RssAccessMode;

class FeedBundleServiceTest {

  private FeedBundleMapper feedBundleMapper;
  private ChannelMapper channelMapper;
  private PlaylistMapper playlistMapper;
  private EpisodeMapper episodeMapper;
  private SystemConfigService systemConfigService;
  private AccountService accountService;
  private AppBaseUrlResolver appBaseUrlResolver;
  private MediaService mediaService;
  private FeedBundleService feedBundleService;

  @BeforeEach
  void setUp() {
    feedBundleMapper = mock(FeedBundleMapper.class);
    channelMapper = mock(ChannelMapper.class);
    playlistMapper = mock(PlaylistMapper.class);
    episodeMapper = mock(EpisodeMapper.class);
    systemConfigService = mock(SystemConfigService.class);
    accountService = mock(AccountService.class);
    appBaseUrlResolver = mock(AppBaseUrlResolver.class);
    mediaService = mock(MediaService.class);

    feedBundleService = new FeedBundleService(
        feedBundleMapper,
        channelMapper,
        playlistMapper,
        episodeMapper,
        systemConfigService,
        accountService,
        appBaseUrlResolver,
        mediaService);
  }

  @Test
  void autoModeMatchesNewlyAddedFeedsBySourceDownloadTypeAndKeywords() {
    Channel ytAudioTech = Channel.builder()
        .id("UC_TECH_1")
        .title("AI Daily Podcast")
        .source("YOUTUBE")
        .downloadType(DownloadType.AUDIO)
        .language("zh-TW")
        .autoDownloadEnabled(true)
        .build();
    Channel ytVideoGaming = Channel.builder()
        .id("UC_GAME_1")
        .title("Gaming Live Stream")
        .source("YOUTUBE")
        .downloadType(DownloadType.VIDEO)
        .language("en")
        .autoDownloadEnabled(false)
        .build();
    Playlist biliAudio = Playlist.builder()
        .id("BL_PL_1")
        .title("Bilibili AI Digest")
        .source("BILIBILI")
        .downloadType(DownloadType.AUDIO)
        .language("zh")
        .autoDownloadEnabled(true)
        .build();

    FeedBundle autoAudioAiBundle = FeedBundle.builder()
        .id("bundle-ai")
        .title("AI Audio Only")
        .mode(FeedBundle.MODE_AUTO)
        .ruleSources("YOUTUBE,BILIBILI")
        .ruleDownloadTypes("AUDIO")
        .ruleTitleInclude("AI")
        .ruleAutoDownloadOnly(true)
        .build();

    List<Feed> matched = feedBundleService.resolveMatchedFeeds(
        autoAudioAiBundle, List.of(ytAudioTech, ytVideoGaming, biliAudio));
    assertEquals(2, matched.size());
    assertTrue(matched.stream().anyMatch(f -> "UC_TECH_1".equals(f.getId())));
    assertTrue(matched.stream().anyMatch(f -> "BL_PL_1".equals(f.getId())));

    // Newly added matching channel should join dynamically
    Channel newYtAiChannel = Channel.builder()
        .id("UC_TECH_2")
        .title("Silicon AI Briefing")
        .source("YOUTUBE")
        .downloadType(DownloadType.AUDIO)
        .autoDownloadEnabled(true)
        .build();

    List<Feed> matchedAfterAdd = feedBundleService.resolveMatchedFeeds(
        autoAudioAiBundle, List.of(ytAudioTech, ytVideoGaming, biliAudio, newYtAiChannel));
    assertEquals(3, matchedAfterAdd.size());
    assertTrue(matchedAfterAdd.stream().anyMatch(f -> "UC_TECH_2".equals(f.getId())));
  }

  @Test
  void manualAndHybridModesRespectIncludeAndExcludeKeys() {
    Channel ch1 = Channel.builder().id("UC1").title("Channel One").source("YOUTUBE").build();
    Channel ch2 = Channel.builder().id("UC2").title("Tech Two").source("YOUTUBE").build();
    Playlist pl1 = Playlist.builder().id("PL1").title("My Manual Playlist").source("BILIBILI").build();

    FeedBundle manualBundle = FeedBundle.builder()
        .id("m1")
        .mode(FeedBundle.MODE_MANUAL)
        .includeFeedKeys("CHANNEL:UC1,PLAYLIST:PL1")
        .build();
    List<Feed> manualMatched = feedBundleService.resolveMatchedFeeds(manualBundle, List.of(ch1, ch2, pl1));
    assertEquals(2, manualMatched.size());
    assertFalse(manualMatched.stream().anyMatch(f -> "UC2".equals(f.getId())));

    FeedBundle hybridBundle = FeedBundle.builder()
        .id("h1")
        .mode(FeedBundle.MODE_HYBRID)
        .ruleSources("YOUTUBE")
        .includeFeedKeys("PLAYLIST:PL1")
        .excludeFeedKeys("CHANNEL:UC1")
        .build();
    List<Feed> hybridMatched = feedBundleService.resolveMatchedFeeds(hybridBundle, List.of(ch1, ch2, pl1));
    assertEquals(2, hybridMatched.size());
    assertTrue(hybridMatched.stream().anyMatch(f -> "UC2".equals(f.getId())));
    assertTrue(hybridMatched.stream().anyMatch(f -> "PL1".equals(f.getId())));
    assertFalse(hybridMatched.stream().anyMatch(f -> "UC1".equals(f.getId())));
  }

  @Test
  void rssAccessModeEnforcesMixedPublicAndPrivatePolicies() {
    assertTrue(RssAccessMode.PUBLIC.isEffectivePublic(false));
    assertTrue(RssAccessMode.PUBLIC.isEffectivePublic(true));

    // PRIVATE always requires API key, even when global public RSS is ON
    assertFalse(RssAccessMode.PRIVATE.isEffectivePublic(false));
    assertFalse(RssAccessMode.PRIVATE.isEffectivePublic(true));

    // INHERIT follows global public RSS toggle
    assertFalse(RssAccessMode.INHERIT.isEffectivePublic(false));
    assertTrue(RssAccessMode.INHERIT.isEffectivePublic(true));
  }

  @Test
  void createBundleRejectsInvalidSlug() {
    when(feedBundleMapper.selectOne(any())).thenReturn(null);
    FeedBundle invalid = FeedBundle.builder()
        .title("Bad Slug Bundle")
        .slug("bad slug!!")
        .build();
    assertThrows(BusinessException.class, () -> feedBundleService.createBundle(invalid));
  }
}
