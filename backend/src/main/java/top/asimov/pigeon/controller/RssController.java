package top.asimov.pigeon.controller;

import cn.dev33.satoken.apikey.SaApiKeyManager;
import cn.dev33.satoken.context.SaHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.asimov.pigeon.service.ChannelService;
import top.asimov.pigeon.service.PlaylistService;
import top.asimov.pigeon.service.RssService;
import top.asimov.pigeon.service.SystemConfigService;

@RestController
@RequestMapping("/api/rss")
public class RssController {

  private final RssService rssService;
  private final SystemConfigService systemConfigService;
  private final ChannelService channelService;
  private final PlaylistService playlistService;

  public RssController(RssService rssService, SystemConfigService systemConfigService,
      ChannelService channelService, PlaylistService playlistService) {
    this.rssService = rssService;
    this.systemConfigService = systemConfigService;
    this.channelService = channelService;
    this.playlistService = playlistService;
  }

  @GetMapping(value = {"/all.xml", "/unified.xml"}, produces = MediaType.APPLICATION_XML_VALUE)
  public ResponseEntity<String> getAllRssFeed() {
    if (!authorizeRssAccess(systemConfigService.isUnifiedFeedPublic())) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body("API key is required or public RSS link is disabled.");
    }
    try {
      String rssXml = rssService.generateAllRssFeed();
      return ResponseEntity.ok(rssXml);
    } catch (Exception e) {
      return ResponseEntity.internalServerError().body("无法生成 RSS feed。");
    }
  }

  @GetMapping(value = "/{channelIdentification}.xml", produces = MediaType.APPLICATION_XML_VALUE)
  public ResponseEntity<String> getRssFeed(@PathVariable String channelIdentification) {
    if (!authorizeRssAccess(channelService.isPublicLinkEnabled(channelIdentification))) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body("API key is required or public RSS link is disabled.");
    }
    try {
      String rssXml = rssService.generateRssFeed(channelIdentification);
      return ResponseEntity.ok(rssXml);
    } catch (Exception e) {
      return ResponseEntity.internalServerError().body("无法生成 RSS feed。");
    }
  }

  @GetMapping(value = "/playlist/{playlistId}.xml", produces = MediaType.APPLICATION_XML_VALUE)
  public ResponseEntity<String> getPlaylistRssFeed(@PathVariable String playlistId) {
    if (!authorizeRssAccess(playlistService.isPublicLinkEnabled(playlistId))) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body("API key is required or public RSS link is disabled.");
    }
    try {
      String rssXml = rssService.generatePlaylistRssFeed(playlistId);
      return ResponseEntity.ok(rssXml);
    } catch (Exception e) {
      return ResponseEntity.internalServerError().body("无法生成 RSS feed。");
    }
  }

  private boolean authorizeRssAccess(boolean feedPublicEnabled) {
    var template = SaApiKeyManager.getSaApiKeyTemplate();
    String apiKey = template.readApiKeyValue(SaHolder.getRequest());
    if (StringUtils.hasText(apiKey)) {
      try {
        template.checkApiKey(apiKey);
        return true;
      } catch (Exception e) {
        return false;
      }
    }
    return systemConfigService.isPublicRssEnabled() || feedPublicEnabled;
  }
}
