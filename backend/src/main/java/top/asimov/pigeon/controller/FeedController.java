package top.asimov.pigeon.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.util.SaResult;
import java.io.IOException;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.service.FeedService;

@SaCheckLogin
@RestController
@RequestMapping("/api/feed")
public class FeedController {

  private final FeedService feedService;

  public FeedController(FeedService feedService) {
    this.feedService = feedService;
  }

  @GetMapping("/list")
  public SaResult listAll() {
    return SaResult.data(feedService.listAll());
  }

  @GetMapping("/{type}/detail/{id}")
  public SaResult detail(@PathVariable String type, @PathVariable String id) {
    if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
      return SaResult.data(feedService.unifiedDetail());
    }
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.detail(feedType, id));
  }

  @GetMapping("/{type}/subscribe/{id}")
  public SaResult subscribe(@PathVariable String type, @PathVariable String id) {
    if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
      return SaResult.data(feedService.getUnifiedSubscribeUrl());
    }
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.getSubscribeUrl(feedType, id));
  }

  @GetMapping("/{type}/subscribe-info/{id}")
  public SaResult subscribeInfo(@PathVariable String type, @PathVariable String id) {
    if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
      return SaResult.data(feedService.getUnifiedSubscribeInfo());
    }
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.getSubscribeInfo(feedType, id));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/public-link/{id}")
  public SaResult updatePublicLink(@PathVariable String type, @PathVariable String id,
      @RequestBody Map<String, Object> payload) {
    Object accessModeObj = payload != null ? payload.get("accessMode") : null;
    if (accessModeObj instanceof String accessModeStr) {
      if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
        return SaResult.data(feedService.updateUnifiedAccessMode(accessModeStr));
      }
      FeedType feedType = feedService.resolveType(type);
      return SaResult.data(feedService.updateAccessMode(feedType, id, accessModeStr));
    }
    boolean enabled = payload != null && Boolean.TRUE.equals(payload.get("enabled"));
    if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
      return SaResult.data(feedService.updateUnifiedPublicLink(enabled));
    }
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.updatePublicLink(feedType, id, enabled));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/history/{id}")
  public SaResult fetchHistory(@PathVariable String type, @PathVariable String id) {
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.fetchHistory(feedType, id));
  }

  @SaCheckRole("admin")
  @PutMapping("/{type}/config/{id}")
  public SaResult updateConfig(@PathVariable String type, @PathVariable String id,
      @RequestBody Map<String, Object> payload) {
    if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
      return SaResult.data(feedService.updateUnifiedConfig(payload));
    }
    payload.remove("customCoverExt");
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.updateConfig(feedType, id, payload));
  }

  @SaCheckRole("admin")
  @PatchMapping("/{type}/config/{id}")
  public SaResult patchConfig(@PathVariable String type, @PathVariable String id,
      @RequestBody Map<String, Object> payload) {
    return SaResult.data(feedService.patchConfig(type, id, payload));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/{id}/cover")
  public SaResult uploadCover(@PathVariable String type, @PathVariable String id,
      @RequestParam("file") MultipartFile file) {
    try {
      if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
        feedService.updateUnifiedCustomCover(file);
        return SaResult.ok();
      }
      FeedType feedType = feedService.resolveType(type);
      feedService.updateCustomCover(feedType, id, file);
      return SaResult.ok();
    } catch (IOException e) {
      return SaResult.error(e.getMessage());
    }
  }

  @SaCheckRole("admin")
  @DeleteMapping("/{type}/{id}/cover")
  public SaResult deleteCustomCover(@PathVariable String type, @PathVariable String id) {
    try {
      if ("unified".equalsIgnoreCase(type) || "all".equalsIgnoreCase(id)) {
        feedService.clearUnifiedCustomCover();
        return SaResult.ok();
      }
      FeedType feedType = feedService.resolveType(type);
      feedService.clearCustomCover(feedType, id);
      return SaResult.ok();
    } catch (IOException e) {
      return SaResult.error(e.getMessage());
    }
  }

  @SaCheckRole("admin")
  @PostMapping("/fetch")
  public SaResult fetch(@RequestBody Map<String, String> request) {
    return SaResult.data(feedService.fetch(request));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/preview")
  public SaResult preview(@PathVariable String type, @RequestBody Map<String, Object> payload) {
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.preview(feedType, payload));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/add")
  public SaResult add(@PathVariable String type, @RequestBody Map<String, Object> payload) {
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.add(feedType, payload));
  }

  @SaCheckRole("admin")
  @PostMapping("/{type}/refresh/{id}")
  public SaResult refresh(@PathVariable String type, @PathVariable String id) {
    FeedType feedType = feedService.resolveType(type);
    return SaResult.data(feedService.refresh(feedType, id));
  }

  @SaCheckRole("admin")
  @DeleteMapping("/{type}/delete/{id}")
  public SaResult delete(@PathVariable String type, @PathVariable String id) {
    FeedType feedType = feedService.resolveType(type);
    feedService.delete(feedType, id);
    return SaResult.ok();
  }
}
