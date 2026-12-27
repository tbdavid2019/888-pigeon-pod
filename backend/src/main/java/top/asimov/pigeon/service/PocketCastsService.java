package top.asimov.pigeon.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.config.OutboundProxyHolder;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.UserPocketCastsMapper;
import top.asimov.pigeon.model.entity.UserPocketCasts;
import top.asimov.pigeon.model.enums.FeedType;

/**
 * Experimental Pocket Casts client mirroring the API contract from
 * https://github.com/madisonrickert/pocketcasts-api.
 */
@Slf4j
@Service
public class PocketCastsService {

  private static final String API_BASE = "https://api.pocketcasts.com";
  private static final String LISTS_BASE = "https://lists.pocketcasts.com";
  private static final Set<String> EPISODE_BUCKETS = Set.of(
      "in_progress", "starred", "new_releases", "history");
  private static final Set<String> DISCOVERY_LISTS = Set.of(
      "trending", "popular", "featured");
  private static final Map<String, Integer> PLAYING_STATUS_MAP = Map.of(
      "unplayed", 1,
      "playing", 2,
      "played", 3);

  private final UserPocketCastsMapper userPocketCastsMapper;
  private final ObjectMapper objectMapper;
  private final OutboundProxyHolder outboundProxyHolder;
  private final FeedService feedService;

  public PocketCastsService(UserPocketCastsMapper userPocketCastsMapper,
      ObjectMapper objectMapper, OutboundProxyHolder outboundProxyHolder,
      FeedService feedService) {
    this.userPocketCastsMapper = userPocketCastsMapper;
    this.objectMapper = objectMapper;
    this.outboundProxyHolder = outboundProxyHolder;
    this.feedService = feedService;
  }

  public Map<String, Object> getStatus(String userId) {
    UserPocketCasts record = findByUserId(userId);
    Map<String, Object> res = new LinkedHashMap<>();
    res.put("connected", record != null && StringUtils.hasText(record.getToken()));
    res.put("email", record != null ? record.getEmail() : null);
    res.put("updatedAt", record != null ? record.getUpdatedAt() : null);
    return res;
  }

  @Transactional
  public Map<String, Object> connect(String userId, String email, String password) {
    if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
      throw new BusinessException("Pocket Casts email and password are required");
    }

    String trimmedEmail = email.trim();
    String token = authenticate(trimmedEmail, password);
    return saveConnectedAccount(userId, trimmedEmail, token);
  }

  /**
   * Connects Pocket Casts using a web player Bearer JWT directly (useful for Google/Apple SSO
   * accounts that do not yet have a separate Pocket Casts password).
   */
  @Transactional
  public Map<String, Object> connectWithToken(String userId, String rawToken, String email) {
    if (!StringUtils.hasText(rawToken)) {
      throw new BusinessException("Pocket Casts web player token is required");
    }
    String token = rawToken.trim();
    if (token.length() > 7 && token.substring(0, 7).equalsIgnoreCase("Bearer ")) {
      token = token.substring(7).trim();
    }
    verifyToken(token);
    String resolvedEmail = StringUtils.hasText(email) ? email.trim() : extractEmailFromJwt(token);
    if (!StringUtils.hasText(resolvedEmail)) {
      resolvedEmail = "sso-token-user";
    }
    return saveConnectedAccount(userId, resolvedEmail, token);
  }

  private Map<String, Object> saveConnectedAccount(String userId, String email, String token) {
    UserPocketCasts existing = findByUserId(userId);
    LocalDateTime now = LocalDateTime.now();
    if (existing == null) {
      UserPocketCasts created = UserPocketCasts.builder()
          .id(UUID.randomUUID().toString())
          .userId(userId)
          .email(email)
          .token(token)
          .createdAt(now)
          .updatedAt(now)
          .build();
      userPocketCastsMapper.insert(created);
    } else {
      existing.setEmail(email);
      existing.setToken(token);
      existing.setUpdatedAt(now);
      userPocketCastsMapper.updateById(existing);
    }
    log.info("[pocketcasts] connected account for userId={}", userId);
    return getStatus(userId);
  }

  protected void verifyToken(String token) {
    try {
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(API_BASE + "/user/stats/summary"))
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + token)
          .POST(HttpRequest.BodyPublishers.ofString("{}", StandardCharsets.UTF_8))
          .build();
      HttpResponse<String> response = buildHttpClient()
          .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new BusinessException(
            "Pocket Casts token rejected (HTTP " + response.statusCode() + ")");
      }
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException("Pocket Casts token verification failed: " + e.getMessage());
    }
  }

  private String extractEmailFromJwt(String token) {
    try {
      String[] parts = token.split("\\.");
      if (parts.length < 2) {
        return null;
      }
      byte[] decoded = java.util.Base64.getUrlDecoder().decode(parts[1]);
      JsonNode payload = objectMapper.readTree(decoded);
      String email = payload.path("email").asText(null);
      return StringUtils.hasText(email) ? email : null;
    } catch (Exception ignored) {
      return null;
    }
  }

  @Transactional
  public void disconnect(String userId) {
    userPocketCastsMapper.delete(
        new LambdaQueryWrapper<UserPocketCasts>().eq(UserPocketCasts::getUserId, userId));
  }

  public Map<String, Object> getStats(String userId) {
    return postAuth(userId, "/user/stats/summary", Map.of());
  }

  public Map<String, Object> getSubscriptions(String userId) {
    return postAuth(userId, "/user/podcast/list", Map.of());
  }

  public Map<String, Object> getEpisodes(String userId, String bucket) {
    String normalized = bucket == null ? "" : bucket.trim().toLowerCase();
    if (!EPISODE_BUCKETS.contains(normalized)) {
      throw new BusinessException("Unsupported Pocket Casts episode bucket: " + bucket);
    }
    return postAuth(userId, "/user/" + normalized, Map.of());
  }

  public Map<String, Object> search(String userId, String term) {
    if (!StringUtils.hasText(term)) {
      throw new BusinessException("Search term is required");
    }
    return postAuth(userId, "/discover/search", Map.of("term", term.trim()));
  }

  public Map<String, Object> getDiscoveryList(String listName) {
    String normalized = listName == null ? "" : listName.trim().toLowerCase();
    if (!DISCOVERY_LISTS.contains(normalized)) {
      throw new BusinessException("Unsupported Pocket Casts discovery list: " + listName);
    }
    return sendGetJson(LISTS_BASE + "/" + normalized + ".json");
  }

  public Map<String, Object> subscribe(String userId, String podcastUuid) {
    if (!StringUtils.hasText(podcastUuid)) {
      throw new BusinessException("podcastUuid is required");
    }
    return postAuth(userId, "/user/podcast/subscribe", Map.of("uuid", podcastUuid.trim()));
  }

  public Map<String, Object> unsubscribe(String userId, String podcastUuid) {
    if (!StringUtils.hasText(podcastUuid)) {
      throw new BusinessException("podcastUuid is required");
    }
    return postAuth(userId, "/user/podcast/unsubscribe", Map.of("uuid", podcastUuid.trim()));
  }

  public Map<String, Object> updateEpisode(String userId, Map<String, Object> payload) {
    if (payload == null || !StringUtils.hasText(asText(payload.get("uuid")))
        || !StringUtils.hasText(asText(payload.get("podcast")))) {
      throw new BusinessException("episode uuid and podcast uuid are required");
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("uuid", asText(payload.get("uuid")).trim());
    body.put("podcast", asText(payload.get("podcast")).trim());

    if (payload.containsKey("star") && payload.get("star") != null) {
      boolean starred = payload.get("star") instanceof Boolean b
          ? b
          : "1".equals(String.valueOf(payload.get("star"))) || "true".equalsIgnoreCase(String.valueOf(payload.get("star")));
      body.put("star", starred ? 1 : 0);
      if (!payload.containsKey("status")) {
        body.put("status", 1);
      }
    }
    if (payload.containsKey("status") && payload.get("status") != null) {
      String rawStatus = String.valueOf(payload.get("status")).trim().toLowerCase();
      Integer mapped = PLAYING_STATUS_MAP.get(rawStatus);
      if (mapped == null) {
        try {
          mapped = Integer.parseInt(rawStatus);
        } catch (NumberFormatException ignored) {
          throw new BusinessException("Invalid playing status: " + rawStatus);
        }
      }
      body.put("status", mapped);
    }
    if (payload.get("position") instanceof Number pos) {
      body.put("position", pos.intValue());
    }
    if (payload.get("duration") instanceof Number dur) {
      body.put("duration", dur.intValue());
    }
    return postAuth(userId, "/sync/update_episode", body);
  }

  public Map<String, Object> buildFeedSubscriptionLinks(String feedTypeRaw, String feedId,
      boolean preferPublic) {
    Map<String, Object> subInfo;
    if ("unified".equalsIgnoreCase(feedTypeRaw) || "all".equalsIgnoreCase(feedId)) {
      subInfo = feedService.getUnifiedSubscribeInfo();
    } else {
      FeedType feedType = feedService.resolveType(feedTypeRaw);
      subInfo = feedService.getSubscribeInfo(feedType, feedId);
    }
    boolean canUsePublic = subInfo.containsKey("effectivePublic")
        ? Boolean.TRUE.equals(subInfo.get("effectivePublic"))
        : (Boolean.TRUE.equals(subInfo.get("publicEnabled"))
            || Boolean.TRUE.equals(subInfo.get("globalPublicRssEnabled")));
    String rssUrl = (preferPublic && canUsePublic)
        ? asText(subInfo.get("publicUrl"))
        : asText(subInfo.get("privateUrl"));
    String followWebUrl = "https://pocketcasts.com/follow/" + rssUrl;
    String schemeless = rssUrl.replaceFirst("^https?://", "");
    String appDeepLink = "pktc://subscribe/" + schemeless;

    Map<String, Object> result = new LinkedHashMap<>(subInfo);
    result.put("rssUrl", rssUrl);
    result.put("followWebUrl", followWebUrl);
    result.put("appDeepLink", appDeepLink);
    return result;
  }

  String authenticate(String email, String password) {
    try {
      String requestBody = objectMapper.writeValueAsString(Map.of(
          "email", email,
          "password", password,
          "scope", "webplayer"));
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(API_BASE + "/user/login"))
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
          .build();
      HttpResponse<String> response = buildHttpClient()
          .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new BusinessException("Pocket Casts login failed (HTTP " + response.statusCode() + ")");
      }
      JsonNode json = objectMapper.readTree(response.body());
      String token = json.path("token").asText(null);
      if (!StringUtils.hasText(token)) {
        throw new BusinessException("Pocket Casts login response missing token");
      }
      return token;
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException("Pocket Casts login error: " + e.getMessage());
    }
  }

  protected Map<String, Object> postAuth(String userId, String path, Map<String, Object> body) {
    UserPocketCasts account = findByUserId(userId);
    if (account == null || !StringUtils.hasText(account.getToken())) {
      throw new BusinessException("Pocket Casts account is not connected");
    }
    try {
      String requestBody = objectMapper.writeValueAsString(body == null ? Map.of() : body);
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(API_BASE + path))
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + account.getToken())
          .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
          .build();
      HttpResponse<String> response = buildHttpClient()
          .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() == 401) {
        throw new BusinessException("Pocket Casts session expired; please reconnect");
      }
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new BusinessException("Pocket Casts API error (HTTP " + response.statusCode() + ")");
      }
      if (!StringUtils.hasText(response.body())) {
        return Map.of("ok", true);
      }
      return objectMapper.readValue(response.body(), new TypeReference<>() {});
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException("Pocket Casts request failed: " + e.getMessage());
    }
  }

  protected Map<String, Object> sendGetJson(String url) {
    try {
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(url))
          .timeout(Duration.ofSeconds(20))
          .header("Accept", "application/json")
          .GET()
          .build();
      HttpResponse<String> response = buildHttpClient()
          .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new BusinessException("Pocket Casts list error (HTTP " + response.statusCode() + ")");
      }
      return objectMapper.readValue(response.body(), new TypeReference<>() {});
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException("Pocket Casts discovery fetch failed: " + e.getMessage());
    }
  }

  private UserPocketCasts findByUserId(String userId) {
    return userPocketCastsMapper.selectOne(
        new LambdaQueryWrapper<UserPocketCasts>().eq(UserPocketCasts::getUserId, userId));
  }

  private HttpClient buildHttpClient() {
    HttpClient.Builder builder = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL);
    if (outboundProxyHolder != null) {
      OutboundProxyHolder.OutboundProxySettings proxy = outboundProxyHolder.current();
      if (proxy != null && proxy.enabled() && StringUtils.hasText(proxy.host()) && proxy.port() > 0) {
        builder.proxy(ProxySelector.of(new InetSocketAddress(proxy.host(), proxy.port())));
      }
    }
    return builder.build();
  }

  private String asText(Object val) {
    return val == null ? null : String.valueOf(val);
  }
}
