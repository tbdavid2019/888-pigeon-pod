package top.asimov.pigeon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import top.asimov.pigeon.config.OutboundProxyHolder;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.UserMapper;
import top.asimov.pigeon.mapper.UserPasskeyMapper;
import top.asimov.pigeon.mapper.UserPocketCastsMapper;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.entity.User;
import top.asimov.pigeon.model.enums.FeedType;

class StandaloneFeaturesTest {

  @Test
  void rssService_appendPodcastFooterRespectsFlags() {
    RssService rssService = new RssService(null, null, null, null, null, null, null, null);
    SystemConfig cfg = SystemConfig.builder()
        .podcastFooterEnabled(true)
        .podcastFooterText("david888.com PigeonPod Host 提供")
        .podcastFooterApplyChannel(true)
        .podcastFooterApplyEpisode(false)
        .build();

    assertEquals("Channel desc\n\ndavid888.com PigeonPod Host 提供",
        rssService.appendPodcastFooter("Channel desc", cfg, false));
    assertEquals("Episode desc",
        rssService.appendPodcastFooter("Episode desc", cfg, true));

    cfg.setPodcastFooterEnabled(false);
    assertEquals("Channel desc", rssService.appendPodcastFooter("Channel desc", cfg, false));
  }

  @Test
  void ytDlpRuntimeService_parsesPypiAndComparesVersions() throws Exception {
    YtDlpRuntimeService service = new YtDlpRuntimeService(
        new ObjectMapper(), mock(Executor.class));
    String sampleJson = """
        {
          "info": { "version": "2026.12.12" },
          "releases": {
            "2026.12.10": [],
            "2026.12.12": [],
            "2026.12.27.1000.dev0": []
          }
        }
        """;

    assertEquals("2026.12.12", service.parseLatestVersionFromPypiJson(sampleJson, "stable"));
    assertEquals("2026.12.27.1000.dev0", service.parseLatestVersionFromPypiJson(sampleJson, "nightly"));
    assertTrue(YtDlpRuntimeService.isNewerVersion("2026.12.12", "2026.12.27"));
    assertFalse(YtDlpRuntimeService.isNewerVersion("2026.12.12", "2026.12.12"));
    assertFalse(YtDlpRuntimeService.isNewerVersion("2026.12.27", "2026.12.12"));
  }

  @Test
  void pocketCastsService_buildsPublicAndPrivateFollowLinks() {
    FeedService feedService = mock(FeedService.class);
    when(feedService.resolveType("channel")).thenReturn(FeedType.CHANNEL);
    when(feedService.getSubscribeInfo(FeedType.CHANNEL, "UCBmPfg0DAZkGy95qC6podRw")).thenReturn(Map.of(
        "publicUrl", "https://ipod.david888.com/api/rss/UCBmPfg0DAZkGy95qC6podRw.xml",
        "privateUrl", "https://ipod.david888.com/api/rss/UCBmPfg0DAZkGy95qC6podRw.xml?apikey=secret",
        "publicEnabled", true,
        "globalPublicRssEnabled", false));

    PocketCastsService service = new PocketCastsService(
        mock(UserPocketCastsMapper.class),
        new ObjectMapper(),
        mock(OutboundProxyHolder.class),
        feedService);

    Map<String, Object> links = service.buildFeedSubscriptionLinks("channel", "UCBmPfg0DAZkGy95qC6podRw", true);
    assertEquals("https://ipod.david888.com/api/rss/UCBmPfg0DAZkGy95qC6podRw.xml", links.get("rssUrl"));
    assertEquals("https://pocketcasts.com/follow/https://ipod.david888.com/api/rss/UCBmPfg0DAZkGy95qC6podRw.xml",
        links.get("followWebUrl"));
    assertEquals("pktc://subscribe/ipod.david888.com/api/rss/UCBmPfg0DAZkGy95qC6podRw.xml",
        links.get("appDeepLink"));

    assertThrows(BusinessException.class, () -> service.getEpisodes("0", "invalid_bucket"));
  }

  @Test
  void passkeyService_createsRegistrationOptionsAndValidatesChallenge() {
    UserMapper userMapper = mock(UserMapper.class);
    when(userMapper.selectById("0")).thenReturn(User.builder().id("0").username("admin").build());
    UserPasskeyMapper passkeyMapper = mock(UserPasskeyMapper.class);
    when(passkeyMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(java.util.List.of());
    SystemConfigService sysSvc = mock(SystemConfigService.class);
    when(sysSvc.getCurrentConfig()).thenReturn(SystemConfig.builder().baseUrl("https://ipod.david888.com").build());

    PasskeyService service = new PasskeyService(passkeyMapper, userMapper, sysSvc);
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader("Origin", "https://ipod.david888.com");

    Map<String, Object> options = service.createRegistrationOptions("0", req);
    assertNotNull(options.get("sessionId"));
    @SuppressWarnings("unchecked")
    Map<String, Object> pk = (Map<String, Object>) options.get("publicKey");
    @SuppressWarnings("unchecked")
    Map<String, Object> rp = (Map<String, Object>) pk.get("rp");
    assertEquals("ipod.david888.com", rp.get("id"));

    assertThrows(BusinessException.class, () -> service.verifyAuthenticationAndLogin(Map.of("sessionId", "missing")));
  }
}
