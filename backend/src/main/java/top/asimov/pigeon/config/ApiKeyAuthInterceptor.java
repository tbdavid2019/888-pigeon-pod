package top.asimov.pigeon.config;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import top.asimov.pigeon.mapper.UserMapper;
import top.asimov.pigeon.model.entity.User;

/**
 * Authenticates /api/** and /mcp requests strictly using dedicated Agent / MCP tokens
 * (User.agentApiKey), keeping read-only RSS feed keys (User.apiKey) scoped exclusively to
 * /api/rss/** so shared RSS links never grant MCP or write privileges.
 */
@Slf4j
@Component
public class ApiKeyAuthInterceptor implements HandlerInterceptor {

  private static final String ATTR_SWITCHED = ApiKeyAuthInterceptor.class.getName() + ".SWITCHED";

  private final ObjectMapper objectMapper;
  private final UserMapper userMapper;

  public ApiKeyAuthInterceptor(ObjectMapper objectMapper, UserMapper userMapper) {
    this.objectMapper = objectMapper;
    this.userMapper = userMapper;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
      throws Exception {
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    String token = extractApiKey(request);
    if (!StringUtils.hasText(token)) {
      return true;
    }

    User user = userMapper.selectOne(new QueryWrapper<User>().eq("agent_api_key", token));
    String appPath = extractAppPath(request);
    if (user != null && StringUtils.hasText(user.getId())) {
      if (!isApiKeyAllowedPath(appPath)) {
        writeJsonError(response, HttpStatus.FORBIDDEN, appPath,
            "Agent token cannot access account or provider credential endpoints; use interactive login.");
        return false;
      }
      StpUtil.switchTo(user.getId());
      request.setAttribute(ATTR_SWITCHED, Boolean.TRUE);
      return true;
    }

    log.debug("[auth] Agent token rejected for path={}", appPath);
    writeJsonError(response, HttpStatus.UNAUTHORIZED, appPath,
        "Invalid or missing Agent / MCP token (note: RSS-only apikey tokens cannot access /mcp or /api management routes).");
    return false;
  }

  public static String extractAppPath(HttpServletRequest request) {
    if (request == null) {
      return "";
    }
    String uri = request.getRequestURI();
    if (!StringUtils.hasText(uri)) {
      return "";
    }
    String contextPath = request.getContextPath();
    if (StringUtils.hasText(contextPath) && uri.startsWith(contextPath)) {
      String stripped = uri.substring(contextPath.length());
      return stripped.isEmpty() ? "/" : stripped;
    }
    return uri;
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

  public static boolean isApiKeyAllowedPath(String uri) {
    if (!StringUtils.hasText(uri)) {
      return false;
    }
    // Reject path traversal, encoded dots/separators/null bytes, matrix parameters, or backslashes
    String lower = uri.toLowerCase(java.util.Locale.ROOT);
    if (lower.contains("..")
        || lower.contains("%2e")
        || lower.contains("%2f")
        || lower.contains("%5c")
        || lower.contains("%00")
        || lower.contains(";")
        || lower.contains("\\")) {
      return false;
    }
    String normalized = uri.replaceAll("/{2,}", "/");
    if ("/mcp".equals(normalized) || normalized.startsWith("/mcp/")) {
      return true;
    }
    if (normalized.startsWith("/api/feed/")
        || "/api/feed".equals(normalized)
        || normalized.startsWith("/api/episode/")
        || normalized.startsWith("/api/dashboard/")) {
      return true;
    }
    return normalized.startsWith("/api/ai/tags")
        || normalized.startsWith("/api/ai/feeds")
        || normalized.startsWith("/api/ai/episodes");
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
    return null;
  }

  private void writeJsonError(HttpServletResponse response, HttpStatus status, String uri,
      String message) throws IOException {
    response.setStatus(status.value());
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    if (status == HttpStatus.UNAUTHORIZED
        && ("/mcp".equals(uri) || (uri != null && uri.startsWith("/mcp/")))) {
      response.setHeader("WWW-Authenticate", "Bearer realm=\"PigeonPod MCP\"");
    }
    String body = objectMapper.writeValueAsString(Map.of(
        "code", status.value(),
        "msg", message));
    response.getWriter().write(body);
  }
}
