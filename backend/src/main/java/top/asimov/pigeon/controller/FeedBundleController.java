package top.asimov.pigeon.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import top.asimov.pigeon.model.entity.Episode;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.enums.RssAccessMode;
import top.asimov.pigeon.service.FeedBundleService;

@SaCheckLogin
@RestController
@RequestMapping("/api/feed/bundle")
public class FeedBundleController {

  private final FeedBundleService feedBundleService;
  private final ObjectMapper objectMapper;

  @Autowired
  public FeedBundleController(FeedBundleService feedBundleService, ObjectMapper objectMapper) {
    this.feedBundleService = feedBundleService;
    this.objectMapper = objectMapper;
  }

  @GetMapping("/list")
  public SaResult listBundles() {
    return SaResult.data(feedBundleService.listBundles());
  }

  @GetMapping("/detail/{id}")
  public SaResult detail(@PathVariable String id) {
    return SaResult.data(feedBundleService.getBundle(id));
  }

  @GetMapping("/episodes/{id}")
  public SaResult episodes(
      @PathVariable String id,
      @RequestParam(defaultValue = "1") Integer page,
      @RequestParam(defaultValue = "25") Integer size,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "default") String sort) {
    Page<Episode> result = feedBundleService.bundleEpisodePage(id, new Page<>(page, size), search, sort);
    return SaResult.data(result);
  }

  @GetMapping("/subscribe-info/{id}")
  public SaResult subscribeInfo(@PathVariable String id) {
    return SaResult.data(feedBundleService.getSubscribeInfo(id));
  }

  @SaCheckRole("admin")
  @PostMapping("/preview")
  public SaResult previewMatches(@RequestBody FeedBundle candidate) {
    return SaResult.data(feedBundleService.previewMatches(candidate));
  }

  @SaCheckRole("admin")
  @PostMapping
  public SaResult create(@RequestBody FeedBundle bundle) {
    return SaResult.data(feedBundleService.createBundle(bundle));
  }

  @SaCheckRole("admin")
  @PutMapping("/{id}")
  public SaResult update(@PathVariable String id, @RequestBody Map<String, Object> payload) {
    Map<String, Object> safePayload = payload == null ? new HashMap<>() : new HashMap<>(payload);
    if (!safePayload.containsKey("accessMode")) {
      FeedBundle existing = feedBundleService.getBundle(id);
      if (existing != null && existing.getAccessMode() != null) {
        safePayload.put("accessMode", existing.getAccessMode());
      }
    }
    FeedBundle bundle = objectMapper.convertValue(safePayload, FeedBundle.class);
    return SaResult.data(feedBundleService.updateBundle(id, bundle));
  }

  @SaCheckRole("admin")
  @DeleteMapping("/{id}")
  public SaResult delete(@PathVariable String id) {
    feedBundleService.deleteBundle(id);
    return SaResult.ok();
  }

  @SaCheckRole("admin")
  @PostMapping("/access-mode/{id}")
  public SaResult updateAccessMode(@PathVariable String id,
      @RequestBody Map<String, Object> payload) {
    String modeStr = payload != null && payload.get("accessMode") instanceof String s ? s : null;
    if (modeStr == null && payload != null && payload.get("enabled") instanceof Boolean b) {
      modeStr = b ? RssAccessMode.PUBLIC.name() : RssAccessMode.INHERIT.name();
    }
    RssAccessMode mode = RssAccessMode.resolve(modeStr, null);
    return SaResult.data(feedBundleService.updateAccessMode(id, mode));
  }

  @SaCheckRole("admin")
  @PostMapping("/{id}/cover")
  public SaResult uploadCover(@PathVariable String id, @RequestParam("file") MultipartFile file) {
    try {
      feedBundleService.updateCustomCover(id, file);
      return SaResult.ok();
    } catch (IOException e) {
      return SaResult.error(e.getMessage());
    }
  }

  @SaCheckRole("admin")
  @DeleteMapping("/{id}/cover")
  public SaResult clearCover(@PathVariable String id) {
    try {
      feedBundleService.clearCustomCover(id);
      return SaResult.ok();
    } catch (IOException e) {
      return SaResult.error(e.getMessage());
    }
  }
}
