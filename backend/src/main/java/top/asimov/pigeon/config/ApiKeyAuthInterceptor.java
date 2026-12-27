package top.asimov.pigeon.config;

import cn.dev33.satoken.apikey.SaApiKeyManager;
import cn.dev33.satoken.apikey.model.ApiKeyModel;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Authenticates /api/** and /mcp requests when callers provide a valid PigeonPod API Key via
 * Authorization Bearer, X-API-Key header, apikey header, or apikey query parameter.
 * Uses Sa-Token request-scoped switchTo/endSwitch so no browser session or cookie is created.
 */
@Slf4j
@Component
public class ApiKeyAuthInterceptor implements HandlerInterceptor {

  private static final String ATTR_SWITCHED = ApiKeyAuthInterceptor.class.getName() + ".SWITCHED";

  private final ObjectMapper objectMapper;

  public ApiKeyAuthInterceptor(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
      throws Exception {
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    String apiKey = extractApiKey(request);
    if (!StringUtils.hasText(apiKey)) {
      return true;
    }

    try {
      ApiKeyModel model = SaApiKeyManager.getSaApiKeyTemplate().checkApiKey(apiKey);
      if (model != null && model.getLoginId() != null) {
        StpUtil.switchTo(model.getLoginId());
        request.setAttribute(ATTR_SWITCHED, Boolean.TRUE);
        return true;
      }
    } catch (Exception e) {
      log.debug("[auth] API key rejected for path={}: {}", request.getRequestURI(), e.getMessage());
    }

    writeUnauthorized(response, request.getRequestURI(), "Invalid API key");
    return false;
  }

  @Override
  public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
      Object handler, Exception ex) {
    if (Boolean.TRUE.equals(request.getAttribute(ATTR_SWITCHED))) {
      try {
        StpUtil.endSwitch();
      } catch (Exception ignored) {
        // ignore cleanup edge cases
      }
    }
  }

  public static String extractApiKey(HttpServletRequest request) {
    if (request == null) {
      return null;
    }
    String authHeader = request.getHeader("Authorization");
    if (StringUtils.hasText(authHeader)) {
      String trimmed = authHeader.trim();
      if (trimmed.length() > 7 && trimmed.substring(0, 7).equalsIgnoreCase("Bearer ")) {
        String bearer = trimmed.substring(7).trim();
        if (StringUtils.hasText(bearer)) {
          return bearer;
        }
      }
    }
    String xApiKey = request.getHeader("X-API-Key");
    if (StringUtils.hasText(xApiKey)) {
      return xApiKey.trim();
    }
    String headerApiKey = request.getHeader("apikey");
    if (StringUtils.hasText(headerApiKey)) {
      return headerApiKey.trim();
    }
    String queryApiKey = request.getParameter("apikey");
    if (StringUtils.hasText(queryApiKey)) {
      return queryApiKey.trim();
    }
    String camelQuery = request.getParameter("apiKey");
    if (StringUtils.hasText(camelQuery)) {
      return camelQuery.trim();
    }
    return null;
  }

  private void writeUnauthorized(HttpServletResponse response, String uri, String message)
      throws IOException {
    response.setStatus(HttpStatus.UNAUTHORIZED.value());
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    if ("/mcp".equals(uri) || (uri != null && uri.startsWith("/mcp/"))) {
      response.setHeader("WWW-Authenticate", "Bearer realm=\"PigeonPod MCP\"");
    }
    String body = objectMapper.writeValueAsString(Map.of(
        "code", 401,
        "msg", message));
    response.getWriter().write(body);
  }
}
