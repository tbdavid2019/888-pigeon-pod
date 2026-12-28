package top.asimov.pigeon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.Playlist;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.model.enums.RssAccessMode;

class PublicFeedServiceTest {

  @Test
  void shouldExposeOnlyEffectivePublicFeedsWithoutApiKeys() {
    FeedService feedService = mock(FeedService.class);
    FeedBundleService feedBundleService = mock(FeedBundleService.class);
    SystemConfigService systemConfigService = mock(SystemConfigService.class);
    AgentDiscoveryService agentDiscoveryService = new AgentDiscoveryService(systemConfigService);

    when(systemConfigService.getCurrentConfig()).thenReturn(
        SystemConfig.builder().baseUrl("https://ipod.david888.com").build());
    when(systemConfigService.isPublicRssEnabled()).thenReturn(false);
    when(systemConfigService.getUnifiedFeedAccessMode()).thenReturn(RssAccessMode.INHERIT);

    Channel publicChannel = Channel.builder()
        .id("UC_PUB")
        .title("Public Tech")
        .accessMode("PUBLIC")
        .publicLinkEnabled(true)
        .source("YOUTUBE")
        .build();

    Channel inheritChannel = Channel.builder()
        .id("UC_INH")
        .title("Inherit Show")
        .accessMode("INHERIT")
        .publicLinkEnabled(false)
        .source("YOUTUBE")
        .build();

    Playlist privatePlaylist = Playlist.builder()
        .id("PL_PRIV")
        .title("Private Notes")
        .accessMode("PRIVATE")
        .publicLinkEnabled(false)
        .source("YOUTUBE")
        .build();

    when(feedService.listAll()).thenReturn(List.of(publicChannel, inheritChannel, privatePlaylist));

    FeedBundle publicBundle = FeedBundle.builder()
        .id("b-pub")
        .slug("ai-digest")
        .title("AI Digest Bundle")
        .accessMode("PUBLIC")
        .build();
    FeedBundle privateBundle = FeedBundle.builder()
        .id("b-priv")
        .slug("private-bundle")
        .title("Private Bundle")
        .accessMode("PRIVATE")
        .build();
    when(feedBundleService.listBundles()).thenReturn(List.of(publicBundle, privateBundle));
    when(feedBundleService.resolveAccessMode(publicBundle)).thenReturn(RssAccessMode.PUBLIC);
    when(feedBundleService.resolveAccessMode(privateBundle)).thenReturn(RssAccessMode.PRIVATE);

    PublicFeedService service = new PublicFeedService(
        feedService, feedBundleService, systemConfigService, agentDiscoveryService);

    Map<String, Object> result = service.listPublicFeeds(new MockHttpServletRequest());
    assertEquals(2, result.get("count"));

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> feeds = (List<Map<String, Object>>) result.get("feeds");
    assertEquals(2, feeds.size());
    assertEquals("https://ipod.david888.com/api/rss/bundle/ai-digest.xml", feeds.get(0).get("rssUrl"));
    assertEquals("https://ipod.david888.com/api/rss/UC_PUB.xml", feeds.get(1).get("rssUrl"));

    String serialized = result.toString();
    assertFalse(serialized.contains("apikey="));
    assertFalse(serialized.contains("Inherit Show"));
    assertFalse(serialized.contains("Private Notes"));
    assertFalse(serialized.contains("Private Bundle"));

    // Now turn global public RSS ON: inheritChannel & unified feed appear, PRIVATE still stays hidden
    when(systemConfigService.isPublicRssEnabled()).thenReturn(true);
    Map<String, Object> globalOnResult = service.listPublicFeeds(new MockHttpServletRequest());
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> globalFeeds = (List<Map<String, Object>>) globalOnResult.get("feeds");
    assertEquals(4, globalFeeds.size());
    String globalSerialized = globalOnResult.toString();
    assertTrue(globalSerialized.contains("https://ipod.david888.com/api/rss/all.xml"));
    assertTrue(globalSerialized.contains("https://ipod.david888.com/api/rss/UC_INH.xml"));
    assertFalse(globalSerialized.contains("PL_PRIV"));
    assertFalse(globalSerialized.contains("b-priv"));
  }
}
