package top.asimov.pigeon.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.AttestedCredentialDataConverter;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.credential.CredentialRecord;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticationRequest;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.RegistrationRequest;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.UserMapper;
import top.asimov.pigeon.mapper.UserPasskeyMapper;
import top.asimov.pigeon.model.entity.SystemConfig;
import top.asimov.pigeon.model.entity.User;
import top.asimov.pigeon.model.entity.UserPasskey;

@Slf4j
@Service
public class PasskeyService {

  private static final long CHALLENGE_TTL_MILLIS = 5 * 60 * 1000L;
  private static final Base64.Encoder B64URL_ENC = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder B64URL_DEC = Base64.getUrlDecoder();

  private final UserPasskeyMapper passkeyMapper;
  private final UserMapper userMapper;
  private final SystemConfigService systemConfigService;
  private final WebAuthnManager webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager();
  private final AttestedCredentialDataConverter attestedCredentialDataConverter =
      new AttestedCredentialDataConverter(new ObjectConverter());
  private final SecureRandom secureRandom = new SecureRandom();
  private final Map<String, ChallengeSession> challengeStore = new ConcurrentHashMap<>();

  public PasskeyService(UserPasskeyMapper passkeyMapper, UserMapper userMapper,
      SystemConfigService systemConfigService) {
    this.passkeyMapper = passkeyMapper;
    this.userMapper = userMapper;
    this.systemConfigService = systemConfigService;
  }

  public boolean hasAnyPasskey() {
    Long count = passkeyMapper.selectCount(null);
    return count != null && count > 0;
  }

  public List<UserPasskey> listUserPasskeys(String userId) {
    return passkeyMapper.selectList(
        new LambdaQueryWrapper<UserPasskey>()
            .eq(UserPasskey::getUserId, userId)
            .orderByDesc(UserPasskey::getCreatedAt));
  }

  public Map<String, Object> createRegistrationOptions(String userId, HttpServletRequest request) {
    User user = userMapper.selectById(userId);
    if (user == null) {
      throw new BusinessException("User not found");
    }

    RpContext rp = resolveRpContext(request);
    byte[] challengeBytes = randomBytes(32);
    String challengeB64 = B64URL_ENC.encodeToString(challengeBytes);
    String sessionId = UUID.randomUUID().toString();
    purgeExpiredChallenges();
    challengeStore.put(sessionId,
        new ChallengeSession("register", userId, challengeBytes, rp.rpId(), rp.origin(),
            Instant.now().plusMillis(CHALLENGE_TTL_MILLIS)));

    List<Map<String, Object>> excludeCredentials = listUserPasskeys(userId).stream()
        .map(pk -> {
          Map<String, Object> item = new LinkedHashMap<>();
          item.put("type", "public-key");
          item.put("id", pk.getCredentialId());
          return item;
        })
        .toList();

    Map<String, Object> publicKey = new LinkedHashMap<>();
    publicKey.put("challenge", challengeB64);
    publicKey.put("rp", Map.of("id", rp.rpId(), "name", "PigeonPod"));
    publicKey.put("user", Map.of(
        "id", B64URL_ENC.encodeToString(user.getId().getBytes(StandardCharsets.UTF_8)),
        "name", user.getUsername(),
        "displayName", user.getUsername()));
    publicKey.put("pubKeyCredParams", List.of(
        Map.of("type", "public-key", "alg", -7),
        Map.of("type", "public-key", "alg", -257)));
    publicKey.put("timeout", 60000);
    publicKey.put("attestation", "none");
    publicKey.put("excludeCredentials", excludeCredentials);
    publicKey.put("authenticatorSelection", Map.of(
        "residentKey", "preferred",
        "requireResidentKey", false,
        "userVerification", "preferred"));

    return Map.of("sessionId", sessionId, "publicKey", publicKey);
  }

  @Transactional
  public UserPasskey verifyRegistration(String userId, Map<String, Object> payload) {
    String sessionId = asText(payload.get("sessionId"));
    ChallengeSession session = consumeChallenge(sessionId, "register");
    if (!userId.equals(session.userId())) {
      throw new BusinessException("Passkey registration session mismatch");
    }

    byte[] attestationObject = decodeB64Url(asText(payload.get("attestationObject")), "attestationObject");
    byte[] clientDataJSON = decodeB64Url(asText(payload.get("clientDataJSON")), "clientDataJSON");
    String rawLabel = asText(payload.get("label"));
    String label = StringUtils.hasText(rawLabel) ? rawLabel.trim() : "Passkey";

    ServerProperty serverProperty = new ServerProperty(
        new Origin(session.origin()),
        session.rpId(),
        new DefaultChallenge(session.challenge()),
        null);

    RegistrationRequest regRequest = new RegistrationRequest(attestationObject, clientDataJSON);
    RegistrationParameters regParams = new RegistrationParameters(
        serverProperty,
        List.of(
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256),
            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.RS256)),
        false,
        true);

    RegistrationData registrationData;
    try {
      registrationData = webAuthnManager.verify(regRequest, regParams);
    } catch (Exception e) {
      log.warn("[passkey] registration verification failed: {}", e.getMessage());
      throw new BusinessException("Passkey registration verification failed: " + e.getMessage());
    }

    AttestedCredentialData attested = registrationData.getAttestationObject()
        .getAuthenticatorData()
        .getAttestedCredentialData();
    if (attested == null) {
      throw new BusinessException("Passkey credential data missing");
    }

    String credentialId = B64URL_ENC.encodeToString(attested.getCredentialId());
    byte[] serializedAttested = attestedCredentialDataConverter.convert(attested);
    long signCount = registrationData.getAttestationObject().getAuthenticatorData().getSignCount();
    String transports = asText(payload.get("transports"));

    UserPasskey passkey = UserPasskey.builder()
        .id(UUID.randomUUID().toString())
        .userId(userId)
        .credentialId(credentialId)
        .publicKeyCose(B64URL_ENC.encodeToString(serializedAttested))
        .aaguid(attested.getAaguid() != null ? attested.getAaguid().toString() : null)
        .signCount(signCount)
        .transports(StringUtils.hasText(transports) ? transports : null)
        .label(label.length() > 64 ? label.substring(0, 64) : label)
        .createdAt(LocalDateTime.now())
        .build();
    passkeyMapper.insert(passkey);
    log.info("[passkey] registered credentialId={} userId={} label={}", credentialId, userId, passkey.getLabel());
    return passkey;
  }

  public Map<String, Object> createAuthenticationOptions(String username, HttpServletRequest request) {
    RpContext rp = resolveRpContext(request);
    byte[] challengeBytes = randomBytes(32);
    String challengeB64 = B64URL_ENC.encodeToString(challengeBytes);
    String sessionId = UUID.randomUUID().toString();
    purgeExpiredChallenges();
    challengeStore.put(sessionId,
        new ChallengeSession("login", null, challengeBytes, rp.rpId(), rp.origin(),
            Instant.now().plusMillis(CHALLENGE_TTL_MILLIS)));

    Map<String, Object> publicKey = new LinkedHashMap<>();
    publicKey.put("challenge", challengeB64);
    publicKey.put("rpId", rp.rpId());
    publicKey.put("timeout", 60000);
    publicKey.put("userVerification", "preferred");

    if (StringUtils.hasText(username)) {
      User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username.trim()));
      if (user != null) {
        List<Map<String, Object>> allowCredentials = listUserPasskeys(user.getId()).stream()
            .map(pk -> {
              Map<String, Object> item = new LinkedHashMap<>();
              item.put("type", "public-key");
              item.put("id", pk.getCredentialId());
              return item;
            })
            .toList();
        if (!allowCredentials.isEmpty()) {
          publicKey.put("allowCredentials", allowCredentials);
        }
      }
    }

    return Map.of("sessionId", sessionId, "publicKey", publicKey);
  }

  @Transactional
  public User verifyAuthenticationAndLogin(Map<String, Object> payload) {
    String sessionId = asText(payload.get("sessionId"));
    ChallengeSession session = consumeChallenge(sessionId, "login");

    String credentialIdB64 = asText(payload.get("credentialId"));
    if (!StringUtils.hasText(credentialIdB64)) {
      throw new BusinessException("Passkey credentialId is required");
    }

    UserPasskey stored = passkeyMapper.selectOne(
        new LambdaQueryWrapper<UserPasskey>().eq(UserPasskey::getCredentialId, credentialIdB64));
    if (stored == null) {
      throw new BusinessException("Unknown passkey credential");
    }

    byte[] credentialId = decodeB64Url(credentialIdB64, "credentialId");
    byte[] authenticatorData = decodeB64Url(asText(payload.get("authenticatorData")), "authenticatorData");
    byte[] clientDataJSON = decodeB64Url(asText(payload.get("clientDataJSON")), "clientDataJSON");
    byte[] signature = decodeB64Url(asText(payload.get("signature")), "signature");
    byte[] userHandle = StringUtils.hasText(asText(payload.get("userHandle")))
        ? decodeB64Url(asText(payload.get("userHandle")), "userHandle")
        : null;

    AttestedCredentialData attested = attestedCredentialDataConverter.convert(
        B64URL_DEC.decode(stored.getPublicKeyCose()));
    CredentialRecord credentialRecord = new CredentialRecordImpl(
        null, null, null, null,
        stored.getSignCount() != null ? stored.getSignCount() : 0L,
        attested, null, null, null, null);

    ServerProperty serverProperty = new ServerProperty(
        new Origin(session.origin()),
        session.rpId(),
        new DefaultChallenge(session.challenge()),
        null);

    AuthenticationRequest authRequest = new AuthenticationRequest(
        credentialId, userHandle, authenticatorData, clientDataJSON, signature);
    AuthenticationParameters authParams = new AuthenticationParameters(
        serverProperty, credentialRecord, null, false, true);

    AuthenticationData authData;
    try {
      authData = webAuthnManager.verify(authRequest, authParams);
    } catch (Exception e) {
      log.warn("[passkey] authentication verification failed: {}", e.getMessage());
      throw new BusinessException("Passkey authentication failed: " + e.getMessage());
    }

    long newSignCount = authData.getAuthenticatorData().getSignCount();
    stored.setSignCount(newSignCount);
    stored.setLastUsedAt(LocalDateTime.now());
    passkeyMapper.updateById(stored);

    User user = userMapper.selectById(stored.getUserId());
    if (user == null) {
      throw new BusinessException("Passkey owner user not found");
    }

    StpUtil.login(user.getId());
    log.info("[passkey] login succeeded: userId={} username={} credentialId={}",
        user.getId(), user.getUsername(), stored.getId());
    return User.builder()
        .id(user.getId())
        .username(user.getUsername())
        .apiKey(user.getApiKey())
        .role(user.getRole())
        .dateFormat(user.getDateFormat())
        .createdAt(user.getCreatedAt())
        .updatedAt(user.getUpdatedAt())
        .build();
  }

  @Transactional
  public void deletePasskey(String userId, String passkeyId) {
    UserPasskey passkey = passkeyMapper.selectById(passkeyId);
    if (passkey == null || !userId.equals(passkey.getUserId())) {
      throw new BusinessException("Passkey not found");
    }
    passkeyMapper.deleteById(passkeyId);
  }

  private RpContext resolveRpContext(HttpServletRequest request) {
    String originHeader = request != null ? request.getHeader("Origin") : null;
    SystemConfig config = systemConfigService.getCurrentConfig();
    String configuredBaseUrl = config != null ? config.getBaseUrl() : null;

    String effectiveOrigin = null;
    if (StringUtils.hasText(originHeader)) {
      effectiveOrigin = originHeader.trim();
    } else if (StringUtils.hasText(configuredBaseUrl)) {
      effectiveOrigin = configuredBaseUrl.trim();
    } else if (request != null) {
      String scheme = StringUtils.hasText(request.getHeader("X-Forwarded-Proto"))
          ? request.getHeader("X-Forwarded-Proto")
          : request.getScheme();
      String host = StringUtils.hasText(request.getHeader("X-Forwarded-Host"))
          ? request.getHeader("X-Forwarded-Host")
          : request.getHeader("Host");
      if (StringUtils.hasText(host)) {
        effectiveOrigin = scheme + "://" + host.trim();
      }
    }

    if (!StringUtils.hasText(effectiveOrigin)) {
      throw new BusinessException("Unable to determine WebAuthn origin/rpId");
    }

    URI uri = URI.create(effectiveOrigin);
    String rpId = uri.getHost();
    if (!StringUtils.hasText(rpId)) {
      throw new BusinessException("Invalid WebAuthn origin: " + effectiveOrigin);
    }
    String normalizedOrigin = uri.getScheme() + "://" + uri.getAuthority();
    return new RpContext(rpId, normalizedOrigin);
  }

  private ChallengeSession consumeChallenge(String sessionId, String expectedType) {
    if (!StringUtils.hasText(sessionId)) {
      throw new BusinessException("Passkey challenge sessionId is required");
    }
    ChallengeSession session = challengeStore.remove(sessionId);
    if (session == null || Instant.now().isAfter(session.expiresAt())) {
      throw new BusinessException("Passkey challenge expired or invalid");
    }
    if (!expectedType.equals(session.type())) {
      throw new BusinessException("Passkey challenge type mismatch");
    }
    return session;
  }

  private void purgeExpiredChallenges() {
    Instant now = Instant.now();
    challengeStore.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
  }

  private byte[] randomBytes(int len) {
    byte[] bytes = new byte[len];
    secureRandom.nextBytes(bytes);
    return bytes;
  }

  private byte[] decodeB64Url(String raw, String fieldName) {
    if (!StringUtils.hasText(raw)) {
      throw new BusinessException("Missing passkey field: " + fieldName);
    }
    return B64URL_DEC.decode(raw.trim());
  }

  private String asText(Object val) {
    return val == null ? null : String.valueOf(val);
  }

  private record ChallengeSession(String type, String userId, byte[] challenge,
                                  String rpId, String origin, Instant expiresAt) {
  }

  private record RpContext(String rpId, String origin) {
  }
}
