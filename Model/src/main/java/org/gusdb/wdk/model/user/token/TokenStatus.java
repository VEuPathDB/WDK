package org.gusdb.wdk.model.user.token;

import org.gusdb.fgputil.functional.Either;
import org.gusdb.oauth2.client.ValidatedToken;

public class TokenStatus extends Either<ValidatedToken,Unauthenticated> {

  public static TokenStatus valid(ValidatedToken token) {
    return new TokenStatus(token, null);
  }

  public static TokenStatus unauthenticated(Unauthenticated badAuth) {
    return new TokenStatus(null, badAuth);
  }

  private TokenStatus(ValidatedToken left, Unauthenticated right) {
    super(left, right);
  }

  public boolean isValid() {
    return isLeft();
  }

  public boolean isRegisteredUser() {
    return !isUnauthenticatedOrGuest();
  }

  public boolean isUnauthenticatedOrGuest() {
    return isRight() || getLeft().isGuest();
  }

  public boolean isMissing() {
    return isRight() && getRight().getStatus() == BadTokenStatus.MISSING;
  }
}