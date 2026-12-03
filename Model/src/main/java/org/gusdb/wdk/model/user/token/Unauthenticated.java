package org.gusdb.wdk.model.user.token;

import org.gusdb.fgputil.Tuples.ThreeTuple;
import org.gusdb.oauth2.exception.ExpiredTokenException;
import org.gusdb.oauth2.exception.InvalidTokenException;

public class Unauthenticated extends ThreeTuple<String, BadTokenStatus, Exception> {

  static Unauthenticated missing() {
    return new Unauthenticated(null, BadTokenStatus.MISSING, new NullPointerException());
  }

  static Unauthenticated invalid(String rawToken, InvalidTokenException e) {
    return new Unauthenticated(rawToken, BadTokenStatus.INVALID, e);
  }

  static Unauthenticated expired(String rawToken, ExpiredTokenException e) {
    return new Unauthenticated(rawToken, BadTokenStatus.EXPIRED, e);
  }

  private Unauthenticated(String rawToken, BadTokenStatus status, Exception cause) {
    super(rawToken, status,cause);
  }

  public String getRawToken() {
    return getFirst();
  }

  public BadTokenStatus getStatus() {
    return getSecond();
  }

  public Exception getCause() {
    return getThird();
  }
}