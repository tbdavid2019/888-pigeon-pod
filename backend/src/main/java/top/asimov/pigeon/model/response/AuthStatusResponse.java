package top.asimov.pigeon.model.response;

import top.asimov.pigeon.model.entity.User;

public record AuthStatusResponse(boolean authEnabled, boolean loginCaptchaEnabled, User user,
                                 boolean passkeyAvailable) {

  public AuthStatusResponse(boolean authEnabled, boolean loginCaptchaEnabled, User user) {
    this(authEnabled, loginCaptchaEnabled, user, false);
  }
}
