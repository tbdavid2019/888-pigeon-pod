package top.asimov.pigeon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.asimov.pigeon.config.AppBaseUrlResolver;
import top.asimov.pigeon.mapper.ChannelMapper;
import top.asimov.pigeon.mapper.EpisodeMapper;
import top.asimov.pigeon.mapper.FeedBundleMapper;
import top.asimov.pigeon.mapper.PlaylistMapper;
import top.asimov.pigeon.model.entity.Channel;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedBundle;
import top.asimov.pigeon.model.entity.FeedTag;

class LlmAndTagServiceTest {

  @Test
  void parseClassificationReply_enforcesClosedTagAllowlistAndMaxCount() {
    LlmService llmService = new LlmService(
        mock(SystemConfigService.class),
        mock(FeedTagService.class),
        mock(ChannelMapper.class),
        mock(PlaylistMapper.class),
        mock(EpisodeMapper.class),
        new ObjectMapper());

    List<FeedTag> allowed = List.of(
        FeedTag.builder().id("tag-ai").slug("ai-tech").name("AI 與科技").build(),
        FeedTag.builder().id("tag-fin").slug("finance").name("財經投資").build(),
        FeedTag.builder().id("tag-eng").slug("english").name("語言學習").build());

    // Simulate LLM returning markdown JSON containing both valid slugs/names and hallucinated words
    String rawReply = """
        ```json
        {
          "tagSlugs": ["ai-tech", "hallucinated-word", "隨機斷詞", "財經投資", "english"],
          "summary": "這是一個聚焦 AI 趨勢與科技股分析的 Podcast 頻道。"
        }
        ```
        """;

    LlmService.ClassificationOutput out = llmService.parseClassificationReply(rawReply, allowed, 2);
    assertTrue(out.valid());
    assertEquals(List.of("ai-tech", "finance"), out.tagSlugs());
    assertEquals("這是一個聚焦 AI 趨勢與科技股分析的 Podcast 頻道。", out.summary());

    LlmService.ClassificationOutput invalidOut = llmService.parseClassificationReply("not valid json", allowed, 2);
    assertEquals(false, invalidOut.valid());
    assertTrue(invalidOut.tagSlugs().isEmpty());
  }

  @Test
  void resolveChatCompletionsUrl_handlesOpenAiCompatibleVariants() {
    assertEquals("https://llm.glsoft.ai/v1/chat/completions",
        LlmService.resolveChatCompletionsUrl("https://llm.glsoft.ai/v1"));
    assertEquals("https://llm.glsoft.ai/v1/chat/completions",
        LlmService.resolveChatCompletionsUrl("https://llm.glsoft.ai/v1/"));
    assertEquals("https://api.example.com/v1/chat/completions",
        LlmService.resolveChatCompletionsUrl("https://api.example.com"));
    assertEquals("https://custom.host/api/chat/completions",
        LlmService.resolveChatCompletionsUrl("https://custom.host/api/chat/completions"));
    assertEquals("https://my.azure.example/openai/v1/chat/completions?api-version=2024-02-01",
        LlmService.resolveChatCompletionsUrl("https://my.azure.example/openai/v1/?api-version=2024-02-01"));
    assertEquals(
        LlmService.canonicalizeBaseUrl("https://host.example/v1?route=a"),
        LlmService.canonicalizeBaseUrl("https://HOST.EXAMPLE/v1/?route=a"));
  }

  @Test
  void bundleMatchesRuleTagIdsCleanly() {
    FeedBundleService bundleService = new FeedBundleService(
        mock(FeedBundleMapper.class),
        mock(ChannelMapper.class),
        mock(PlaylistMapper.class),
        mock(EpisodeMapper.class),
        mock(SystemConfigService.class),
        mock(AccountService.class),
        mock(AppBaseUrlResolver.class),
        mock(MediaService.class),
        null);

    FeedTag aiTag = FeedTag.builder().id("tag-ai-tech").slug("ai-tech").name("AI 與科技").build();
    FeedTag newsTag = FeedTag.builder().id("tag-news").slug("news").name("時事新聞").build();

    Channel aiChannel = Channel.builder().id("UC_AI").title("AI Show").source("YOUTUBE").build();
    aiChannel.setTags(List.of(aiTag));

    Channel newsChannel = Channel.builder().id("UC_NEWS").title("Daily News").source("YOUTUBE").build();
    newsChannel.setTags(List.of(newsTag));

    FeedBundle aiBundle = FeedBundle.builder()
        .id("b-ai")
        .mode(FeedBundle.MODE_AUTO)
        .ruleTagIds("tag-ai-tech")
        .build();

    List<Feed> matched = bundleService.resolveMatchedFeeds(aiBundle, List.of(aiChannel, newsChannel));
    assertEquals(1, matched.size());
    assertTrue(matched.stream().anyMatch(f -> "UC_AI".equals(f.getId())));
  }

  @Test
  void parseSuggestedTaxonomy_parsesGlobalTagsCleanly() {
    LlmService llmService = new LlmService(
        mock(SystemConfigService.class),
        mock(FeedTagService.class),
        mock(ChannelMapper.class),
        mock(PlaylistMapper.class),
        mock(EpisodeMapper.class),
        new ObjectMapper());

    String globalReply = """
        ```json
        {
          "tags": [
            {"slug": "geopolitics", "name": "時政評論", "description": "時事政經與深度時評", "color": "orange"},
            {"slug": "ai-tech", "name": "AI 與科技", "description": "人工智慧與軟體工程", "color": "indigo"}
          ]
        }
        ```
        """;

    List<FeedTag> tags = llmService.parseSuggestedTaxonomy(globalReply);
    assertEquals(2, tags.size());
    assertEquals("geopolitics", tags.get(0).getSlug());
    assertEquals("時政評論", tags.get(0).getName());
    assertEquals("ai-tech", tags.get(1).getSlug());
  }
}
