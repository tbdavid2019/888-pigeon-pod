package top.asimov.pigeon.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.asimov.pigeon.service.PocketCastsService;

@SaCheckLogin
@RestController
@RequestMapping("/api/pocketcasts")
public class PocketCastsController {

  private final PocketCastsService pocketCastsService;

  public PocketCastsController(PocketCastsService pocketCastsService) {
    this.pocketCastsService = pocketCastsService;
  }

  @GetMapping("/status")
  public SaResult status() {
    return SaResult.data(pocketCastsService.getStatus(StpUtil.getLoginIdAsString()));
  }

  @PostMapping("/connect")
  public SaResult connect(@RequestBody Map<String, String> payload) {
    String email = payload != null ? payload.get("email") : null;
    String password = payload != null ? payload.get("password") : null;
    return SaResult.data(pocketCastsService.connect(StpUtil.getLoginIdAsString(), email, password));
  }

  @PostMapping("/connect-token")
  public SaResult connectToken(@RequestBody Map<String, String> payload) {
    String token = payload != null ? payload.get("token") : null;
    String email = payload != null ? payload.get("email") : null;
    return SaResult.data(pocketCastsService.connectWithToken(
        StpUtil.getLoginIdAsString(), token, email));
  }

  @PostMapping("/disconnect")
  public SaResult disconnect() {
    pocketCastsService.disconnect(StpUtil.getLoginIdAsString());
    return SaResult.ok();
  }

  @GetMapping("/stats")
  public SaResult stats() {
    return SaResult.data(pocketCastsService.getStats(StpUtil.getLoginIdAsString()));
  }

  @GetMapping("/subscriptions")
  public SaResult subscriptions() {
    return SaResult.data(pocketCastsService.getSubscriptions(StpUtil.getLoginIdAsString()));
  }

  @GetMapping("/episodes/{bucket}")
  public SaResult episodes(@PathVariable String bucket) {
    return SaResult.data(pocketCastsService.getEpisodes(StpUtil.getLoginIdAsString(), bucket));
  }

  @GetMapping("/discovery/{listName}")
  public SaResult discovery(@PathVariable String listName) {
    return SaResult.data(pocketCastsService.getDiscoveryList(listName));
  }

  @GetMapping("/search")
  public SaResult search(@RequestParam String term) {
    return SaResult.data(pocketCastsService.search(StpUtil.getLoginIdAsString(), term));
  }

  @PostMapping("/subscribe")
  public SaResult subscribe(@RequestBody Map<String, String> payload) {
    String uuid = payload != null ? payload.get("uuid") : null;
    return SaResult.data(pocketCastsService.subscribe(StpUtil.getLoginIdAsString(), uuid));
  }

  @PostMapping("/unsubscribe")
  public SaResult unsubscribe(@RequestBody Map<String, String> payload) {
    String uuid = payload != null ? payload.get("uuid") : null;
    return SaResult.data(pocketCastsService.unsubscribe(StpUtil.getLoginIdAsString(), uuid));
  }

  @PostMapping("/episode/update")
  public SaResult updateEpisode(@RequestBody Map<String, Object> payload) {
    return SaResult.data(pocketCastsService.updateEpisode(StpUtil.getLoginIdAsString(), payload));
  }

  @PostMapping("/feed-link")
  public SaResult buildFeedLink(@RequestBody Map<String, Object> payload) {
    String feedType = payload != null && payload.get("feedType") != null
        ? String.valueOf(payload.get("feedType")) : "channel";
    String feedId = payload != null && payload.get("feedId") != null
        ? String.valueOf(payload.get("feedId")) : "";
    boolean preferPublic = payload == null || !payload.containsKey("preferPublic")
        || Boolean.TRUE.equals(payload.get("preferPublic"));
    return SaResult.data(pocketCastsService.buildFeedSubscriptionLinks(feedType, feedId, preferPublic));
  }
}
