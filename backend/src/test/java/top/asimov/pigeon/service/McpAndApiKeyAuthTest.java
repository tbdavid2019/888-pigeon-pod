package top.asimov.pigeon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.asimov.pigeon.config.ApiKeyAuthInterceptor;
import top.asimov.pigeon.config.OutboundProxyHolder;
import top.asimov.pigeon.controller.McpController;
import top.asimov.pigeon.mapper.UserMapper;
import top.asimov.pigeon.mapper.UserPocketCastsMapper;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.entity.User;
import top.asimov.pigeon.model.entity.UserPocketCasts;
import top.asimov.pigeon.model.response.EpisodeStatisticsResponse;

class McpAndApiKeyAuthTest {

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void shouldBuildSkillMarkdownUsingConfiguredBaseUrlWithoutSecrets() {
    SystemConfigService systemConfigService = mock(SystemConfigService.class);
    when(systemConfigService.getCurrentConfig()).thenReturn(
        SystemConfig.builder().baseUrl("https://ipod.david888.com/").build());

    AgentDiscoveryService service = new AgentDiscoveryService(systemConfigService);
    HttpServletRequest request = new MockHttpServletRequest();

    String skill = service.buildSkillMarkdown(request);
    assertTrue(skill.contains("homepage: https://ipod.david888.com"));
    assertTrue(skill.contains("https://ipod.david888.com/mcp"));
    assertTrue(skill.contains("<YOUR_API_KEY>"));
    assertTrue(skill.contains("pigeon_add_feed"));
    assertTrue(skill.contains("PATCH"));

    String llms = service.buildLlmsTxt(request);
    assertTrue(llms.contains("https://ipod.david888.com/skill.md"));
    assertTrue(llms.contains("https://ipod.david888.com/mcp"));
  }

  @Test
  void shouldIgnoreSpoofedForwardedHeadersInDiscoveryBaseUrl() {
    SystemConfigService systemConfigService = mock(SystemConfigService.class);
    when(systemConfigService.getCurrentConfig()).thenReturn(SystemConfig.builder().build());

    AgentDiscoveryService service = new AgentDiscoveryService(systemConfigService);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setScheme("https");
    request.setServerName("ipod.david888.com");
    request.setServerPort(443);
    request.addHeader("X-Forwarded-Proto", "http");
    request.addHeader("X-Forwarded-Host", "attacker.example.com");

    assertEquals("https://ipod.david888.com", service.resolveBaseUrl(request));
  }

  @Test
  void shouldExtractApiKeyFromHeadersAndQueryParams() {
    MockHttpServletRequest bearerReq = new MockHttpServletRequest();
    bearerReq.addHeader("Authorization", "Bearer pp_agent_123");
    assertEquals("pp_agent_123", ApiKeyAuthInterceptor.extractApiKey(bearerReq));

    MockHttpServletRequest xApiKeyReq = new MockHttpServletRequest();
    xApiKeyReq.addHeader("X-API-Key", "pp_agent_456");
    assertEquals("pp_agent_456", ApiKeyAuthInterceptor.extractApiKey(xApiKeyReq));

    MockHttpServletRequest queryReq = new MockHttpServletRequest();
    queryReq.setParameter("apikey", "pp_agent_789");
    assertEquals(null, ApiKeyAuthInterceptor.extractApiKey(queryReq));
  }

  @Test
  void shouldRejectRssOnlyKeyAndInvalidAgentTokenWith401Json() throws Exception {
    UserMapper userMapper = mock(UserMapper.class);
    when(userMapper.selectOne(any())).thenReturn(null);

    ApiKeyAuthInterceptor interceptor = new ApiKeyAuthInterceptor(objectMapper, userMapper);
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
    request.addHeader("Authorization", "Bearer rss-only-key");
    MockHttpServletResponse response = new MockHttpServletResponse();

    boolean allowed = interceptor.preHandle(request, response, new Object());
    assertFalse(allowed);
    assertEquals(401, response.getStatus());
    assertTrue(response.getHeader("WWW-Authenticate").contains("Bearer"));
    assertTrue(response.getContentAsString().contains("RSS-only"));
  }

  @Test
  void shouldRejectAgentTokenForCredentialAndAccountEndpointsWith403() throws Exception {
    UserMapper userMapper = mock(UserMapper.class);
    when(userMapper.selectOne(any())).thenReturn(
        User.builder().id("0").username("david").agentApiKey("pp_agent_valid").build());

    ApiKeyAuthInterceptor interceptor = new ApiKeyAuthInterceptor(objectMapper, userMapper);
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/account/passkey/register/options");
    request.addHeader("Authorization", "Bearer pp_agent_valid");
    MockHttpServletResponse response = new MockHttpServletResponse();

    boolean allowed = interceptor.preHandle(request, response, new Object());
    assertFalse(allowed);
    assertEquals(403, response.getStatus());
    assertTrue(response.getContentAsString().contains("Agent token cannot access"));
  }

  @Test
  void shouldRestrictApiKeyFromAccountAndProviderCredentialPaths() {
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/mcp"));
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/feed/list"));
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/episode/list/ch1"));
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/dashboard/statistics"));
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/ai/tags"));
    assertTrue(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/ai/feeds/channel/ch1/analyze"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/account/passkey/register/options"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/account/change-username"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/account/reset-password"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/account/generate-api-key"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/ai/llm/settings"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/pocketcasts/connect"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/feed/../account/change-username"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/feed/;v=1/../account/change-username"));
    assertFalse(ApiKeyAuthInterceptor.isApiKeyAllowedPath("/api/feed%2F..%2Faccount/change-username"));
  }

  @Test
  void shouldNeverSerializeAgentApiKeyInUserJson() throws Exception {
    User user = User.builder()
        .id("0")
        .username("david")
        .apiKey("rss-key-1")
        .agentApiKey("pp_agent_secret")
        .role("admin")
        .build();
    String json = objectMapper.writeValueAsString(user);
    assertFalse(json.contains("pp_agent_secret"));
    assertTrue(json.contains("rss-key-1"));
  }

  @Test
  void shouldHandleMcpInitializeToolsListAndToolCall() {
    FeedService feedService = mock(FeedService.class);
    FeedBundleService feedBundleService = mock(FeedBundleService.class);
    EpisodeService episodeService = mock(EpisodeService.class);
    DashboardService dashboardService = mock(DashboardService.class);
    SystemConfigService systemConfigService = mock(SystemConfigService.class);
    FeedTagService feedTagService = mock(FeedTagService.class);
    LlmService llmService = mock(LlmService.class);
    AgentDiscoveryService agentDiscoveryService = new AgentDiscoveryService(systemConfigService);

    when(systemConfigService.getCurrentConfig()).thenReturn(
        SystemConfig.builder().baseUrl("https://ipod.david888.com").llmEnabled(true).build());
    when(systemConfigService.isPublicRssEnabled()).thenReturn(false);
    when(systemConfigService.getUnifiedFeedAccessMode())
        .thenReturn(top.asimov.pigeon.model.enums.RssAccessMode.INHERIT);
    when(feedTagService.listTags()).thenReturn(List.of());
    when(dashboardService.getStatistics()).thenReturn(
        EpisodeStatisticsResponse.builder().completedCount(42L).pendingCount(1L).build());

    McpService mcpService = new McpService(
        feedService, feedBundleService, episodeService, dashboardService,
        systemConfigService, feedTagService, llmService, agentDiscoveryService, objectMapper) {
      @Override
      protected void requireAdmin() {
        // Admin role check verified separately in Sa-Token context
      }
    };
    McpController controller = new McpController(mcpService);

    ResponseEntity<?> missingIdResp = controller.handlePost(
        Map.of("jsonrpc", "2.0", "method", "tools/call", "params", Map.of()),
        null,
        new MockHttpServletRequest());
    assertEquals(HttpStatus.BAD_REQUEST, missingIdResp.getStatusCode());

    ResponseEntity<?> initResp = controller.handlePost(
        Map.of("jsonrpc", "2.0", "id", 1, "method", "initialize",
            "params", Map.of("protocolVersion", "2025-03-26")),
        null,
        new MockHttpServletRequest());
    assertEquals(HttpStatus.OK, initResp.getStatusCode());
    String sessionId = initResp.getHeaders().getFirst("Mcp-Session-Id");
    assertNotNull(sessionId);

    ResponseEntity<?> notifyResp = controller.handlePost(
        Map.of("jsonrpc", "2.0", "method", "notifications/initialized"),
        sessionId,
        new MockHttpServletRequest());
    assertEquals(HttpStatus.ACCEPTED, notifyResp.getStatusCode());

    @SuppressWarnings("unchecked")
    ResponseEntity<Map<String, Object>> toolsResp = (ResponseEntity<Map<String, Object>>) controller.handlePost(
        Map.of("jsonrpc", "2.0", "id", 2, "method", "tools/list", "params", Map.of()),
        sessionId,
        new MockHttpServletRequest());
    @SuppressWarnings("unchecked")
    Map<String, Object> toolsResult = (Map<String, Object>) toolsResp.getBody().get("result");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> tools = (List<Map<String, Object>>) toolsResult.get("tools");
    assertEquals(14, tools.size());

    @SuppressWarnings("unchecked")
    ResponseEntity<Map<String, Object>> callResp = (ResponseEntity<Map<String, Object>>) controller.handlePost(
        Map.of("jsonrpc", "2.0", "id", 3, "method", "tools/call",
            "params", Map.of("name", "pigeon_status", "arguments", Map.of())),
        sessionId,
        new MockHttpServletRequest());
    @SuppressWarnings("unchecked")
    Map<String, Object> callResult = (Map<String, Object>) callResp.getBody().get("result");
    assertEquals(false, callResult.get("isError"));
    assertTrue(callResult.toString().contains("completedCount"));

    when(feedService.listAll()).thenReturn(List.of());
    when(feedBundleService.listBundles()).thenReturn(List.of());
    Map<String, Object> feedsRes = mcpService.callTool("pigeon_list_feeds", Map.of());
    assertEquals(false, feedsRes.get("isError"));

    when(feedBundleService.createBundle(any())).thenAnswer(inv -> inv.getArgument(0));
    Map<String, Object> bundleRes = mcpService.callTool("pigeon_manage_bundle", Map.of(
        "action", "create",
        "title", "Tech Shows",
        "mode", "AUTO",
        "ruleTagIds", List.of("tag-ai", "tag-news")));
    assertEquals(false, bundleRes.get("isError"));
    assertTrue(bundleRes.toString().contains("tag-ai,tag-news"));
  }

  @Test
  void shouldConnectPocketCastsWithJwtTokenAndDecodeEmailClaim() {
    UserPocketCastsMapper mapper = mock(UserPocketCastsMapper.class);
    FeedService feedService = mock(FeedService.class);
    OutboundProxyHolder proxyHolder = mock(OutboundProxyHolder.class);

    PocketCastsService service = new PocketCastsService(mapper, objectMapper, proxyHolder, feedService) {
      @Override
      protected void verifyToken(String token) {
        // simulated valid Pocket Casts response
      }
    };

    String header = Base64.getUrlEncoder().withoutPadding()
        .encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8));
    String payload = Base64.getUrlEncoder().withoutPadding()
        .encodeToString("{\"email\":\"david@example.com\"}".getBytes(StandardCharsets.UTF_8));
    String fakeJwt = "Bearer " + header + "." + payload + ".sig";

    when(mapper.selectOne(any())).thenReturn(null);

    Map<String, Object> status = service.connectWithToken("0", fakeJwt, null);
    assertNotNull(status);
    verify(mapper).insert(any(UserPocketCasts.class));
  }
}
