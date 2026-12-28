package top.asimov.pigeon.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.util.SaResult;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.enums.FeedType;
import top.asimov.pigeon.service.AccountService;
import top.asimov.pigeon.service.FeedService;
import top.asimov.pigeon.service.FeedTagService;
import top.asimov.pigeon.service.LlmService;
import top.asimov.pigeon.service.SystemConfigService;

@SaCheckLogin
@RestController
@RequestMapping("/api/ai")
public class AiController {

  private final FeedTagService feedTagService;
  private final LlmService llmService;
  private final SystemConfigService systemConfigService;
  private final AccountService accountService;
  private final FeedService feedService;

  public AiController(
      FeedTagService feedTagService,
      LlmService llmService,
      SystemConfigService systemConfigService,
      AccountService accountService,
      FeedService feedService) {
    this.feedTagService = feedTagService;
    this.llmService = llmService;
    this.systemConfigService = systemConfigService;
    this.accountService = accountService;
    this.feedService = feedService;
  }

  @GetMapping("/tags")
  public SaResult listTags() {
    return SaResult.data(feedTagService.listTags());
  }

  @SaCheckRole("admin")
  @PostMapping("/tags")
  public SaResult createTag(@RequestBody FeedTag tag) {
    return SaResult.data(feedTagService.createTag(tag));
  }

  @SaCheckRole("admin")
  @PutMapping("/tags/{id}")
  public SaResult updateTag(@PathVariable String id, @RequestBody FeedTag tag) {
    return SaResult.data(feedTagService.updateTag(id, tag));
  }

  @SaCheckRole("admin")
  @DeleteMapping("/tags/{id}")
  public SaResult deleteTag(@PathVariable String id) {
    feedTagService.deleteTag(id);
    return SaResult.ok();
  }

  @SaCheckRole("admin")
  @PutMapping("/feeds/{type}/{id}/tags")
  public SaResult setFeedTags(@PathVariable String type, @PathVariable String id,
      @RequestBody Map<String, Object> payload) {
    FeedType feedType = feedService.resolveType(type);
    List<String> tagIds = Collections.emptyList();
    if (payload != null && payload.get("tagIds") instanceof List<?> rawList) {
      tagIds = rawList.stream().filter(x -> x != null).map(String::valueOf).toList();
    }
    return SaResult.data(feedTagService.setFeedTags(feedType, id, tagIds, "MANUAL"));
  }

  @SaCheckRole("admin")
  @PostMapping("/feeds/{type}/{id}/analyze")
  public SaResult analyzeFeed(@PathVariable String type, @PathVariable String id,
      @RequestBody(required = false) Map<String, Object> payload) {
    FeedType feedType = feedService.resolveType(type);
    boolean generateTags = payload == null || !payload.containsKey("generateTags")
        || Boolean.TRUE.equals(payload.get("generateTags"));
    boolean generateSummary = payload == null || !payload.containsKey("generateSummary")
        || Boolean.TRUE.equals(payload.get("generateSummary"));
    return SaResult.data(llmService.analyzeFeed(feedType, id, generateTags, generateSummary));
  }

  @SaCheckRole("admin")
  @PostMapping("/tags/suggest-global")
  public SaResult suggestGlobalTaxonomy(@RequestBody(required = false) Map<String, Object> payload) {
    int targetCount = payload != null && payload.get("targetCount") instanceof Number num
        ? num.intValue() : 10;
    return SaResult.data(llmService.suggestGlobalTaxonomy(targetCount));
  }

  @SaCheckRole("admin")
  @PostMapping("/tags/apply-taxonomy")
  public SaResult applyTaxonomy(@RequestBody Map<String, Object> payload) {
    boolean replaceExisting = payload != null && Boolean.TRUE.equals(payload.get("replaceExisting"));
    List<FeedTag> tags = Collections.emptyList();
    if (payload != null && payload.get("tags") instanceof List<?> rawList) {
      tags = rawList.stream()
          .filter(Map.class::isInstance)
          .map(item -> {
            Map<?, ?> m = (Map<?, ?>) item;
            return FeedTag.builder()
                .slug(m.get("slug") != null ? String.valueOf(m.get("slug")) : null)
                .name(m.get("name") != null ? String.valueOf(m.get("name")) : null)
                .description(m.get("description") != null ? String.valueOf(m.get("description")) : null)
                .color(m.get("color") != null ? String.valueOf(m.get("color")) : "indigo")
                .build();
          })
          .toList();
    }
    return SaResult.data(feedTagService.applyTaxonomy(tags, replaceExisting));
  }

  @SaCheckRole("admin")
  @PostMapping("/feeds/batch-analyze")
  public SaResult batchAnalyze(@RequestBody(required = false) Map<String, Object> payload) {
    boolean onlyUntagged = payload != null && Boolean.TRUE.equals(payload.get("onlyUntagged"));
    return SaResult.data(llmService.startBatchAnalyzeFeeds(onlyUntagged));
  }

  @SaCheckRole("admin")
  @GetMapping("/feeds/batch-status")
  public SaResult batchAnalyzeStatus() {
    return SaResult.data(llmService.getBatchAnalyzeStatus());
  }

  @SaCheckRole("admin")
  @PostMapping("/episodes/{id}/summarize")
  public SaResult summarizeEpisode(@PathVariable String id) {
    return SaResult.data(llmService.summarizeEpisode(id));
  }

  @SaCheckRole("admin")
  @PostMapping("/llm/settings")
  public SaResult updateLlmSettings(@RequestBody Map<String, Object> payload) {
    Boolean enabled = payload != null && payload.containsKey("llmEnabled")
        ? Boolean.TRUE.equals(payload.get("llmEnabled")) : null;
    boolean updateBaseUrl = payload != null && payload.containsKey("llmBaseUrl");
    String baseUrl = updateBaseUrl && payload.get("llmBaseUrl") != null
        ? String.valueOf(payload.get("llmBaseUrl")) : null;
    String apiKey = payload != null && payload.containsKey("llmApiKey") && payload.get("llmApiKey") != null
        ? String.valueOf(payload.get("llmApiKey")) : null;
    Boolean hasApiKey = payload != null && payload.containsKey("hasLlmApiKey")
        ? Boolean.TRUE.equals(payload.get("hasLlmApiKey")) : Boolean.TRUE;
    boolean updateModel = payload != null && payload.containsKey("llmModel");
    String model = updateModel && payload.get("llmModel") != null
        ? String.valueOf(payload.get("llmModel")) : null;
    Boolean autoTag = payload != null && payload.containsKey("llmAutoTagEnabled")
        ? Boolean.TRUE.equals(payload.get("llmAutoTagEnabled")) : null;
    Boolean autoSummary = payload != null && payload.containsKey("llmAutoSummaryEnabled")
        ? Boolean.TRUE.equals(payload.get("llmAutoSummaryEnabled")) : null;
    Integer maxTags = payload != null && payload.get("llmMaxTagsPerFeed") instanceof Number num
        ? num.intValue() : null;
    SystemConfig updated = systemConfigService.updateLlmSettings(
        enabled, updateBaseUrl, baseUrl, apiKey, hasApiKey, updateModel, model,
        autoTag, autoSummary, maxTags);
    return SaResult.data(accountService.sanitizePublicConfig(updated));
  }

  @SaCheckRole("admin")
  @PostMapping("/llm/test")
  public SaResult testLlmConnection(@RequestBody(required = false) Map<String, Object> payload) {
    String baseUrl = payload != null && payload.get("llmBaseUrl") != null
        ? String.valueOf(payload.get("llmBaseUrl")) : null;
    String apiKey = payload != null && payload.get("llmApiKey") != null
        ? String.valueOf(payload.get("llmApiKey")) : null;
    String model = payload != null && payload.get("llmModel") != null
        ? String.valueOf(payload.get("llmModel")) : null;
    return SaResult.data(llmService.testConnection(baseUrl, apiKey, model));
  }
}
