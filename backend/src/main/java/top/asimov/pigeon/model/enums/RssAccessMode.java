package top.asimov.pigeon.model.enums;

import org.springframework.util.StringUtils;

/**
 * Per-feed or per-bundle RSS access policy controlling API key requirements.
 */
public enum RssAccessMode {
  /** Follow the global system_config.public_rss_enabled setting. */
  INHERIT,
  /** Always allow public access without an API key, regardless of global setting. */
  PUBLIC,
  /** Always require a valid API key, even if global public RSS is enabled. */
  PRIVATE;

  public static RssAccessMode resolve(String rawMode, Boolean legacyPublicEnabled) {
    if (StringUtils.hasText(rawMode)) {
      String normalized = rawMode.trim().toUpperCase();
      for (RssAccessMode mode : values()) {
        if (mode.name().equals(normalized)) {
          return mode;
        }
      }
    }
    if (Boolean.TRUE.equals(legacyPublicEnabled)) {
      return PUBLIC;
    }
    return INHERIT;
  }

  public boolean isEffectivePublic(boolean globalPublicRssEnabled) {
    return switch (this) {
      case PUBLIC -> true;
      case PRIVATE -> false;
      case INHERIT -> globalPublicRssEnabled;
    };
  }
}
