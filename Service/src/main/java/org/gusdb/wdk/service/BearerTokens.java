package org.gusdb.wdk.service;

import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.core.Cookie;
import javax.ws.rs.core.HttpHeaders;

import org.gusdb.fgputil.Tuples.ThreeTuple;
import org.gusdb.fgputil.functional.Either;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.oauth2.client.OAuthClient;
import org.gusdb.oauth2.client.ValidatedToken;
import org.gusdb.oauth2.exception.ExpiredTokenException;
import org.gusdb.oauth2.exception.InvalidTokenException;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.model.user.UserFactory;

public class BearerTokens {

  public enum BadTokenStatus {
    MISSING,
    INVALID,
    EXPIRED;
  }

  public static class Unauthenticated extends ThreeTuple<String, BadTokenStatus,Exception> {

    private static Unauthenticated missing() {
      return new Unauthenticated(null, BadTokenStatus.MISSING, new NullPointerException());
    }

    private static Unauthenticated invalid(String rawToken, InvalidTokenException e) {
      return new Unauthenticated(rawToken, BadTokenStatus.INVALID, e);
    }

    private static Unauthenticated expired(String rawToken, ExpiredTokenException e) {
      return new Unauthenticated(rawToken, BadTokenStatus.INVALID, e);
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

  public static class TokenStatus extends Either<ValidatedToken,Unauthenticated> {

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

    public boolean isUnauthenticatedOrGuest() {
      return isRight() || getLeft().isGuest();
    }

    public boolean isMissing() {
      return isRight() && getRight().getStatus() == BadTokenStatus.MISSING;
    }
  }

  public static TokenStatus getBearerTokenStatus(String rawToken, WdkModel wdkModel) {
    if (rawToken == null) {
      return TokenStatus.unauthenticated(Unauthenticated.missing());
    }
    try {
      return TokenStatus.valid(new UserFactory(wdkModel).validateBearerToken(rawToken));
    }
    catch(InvalidTokenException e) {
      return TokenStatus.unauthenticated(Unauthenticated.invalid(rawToken, e));
    }
    catch(ExpiredTokenException e) {
      return TokenStatus.unauthenticated(Unauthenticated.expired(rawToken, e));
    }
  }

  public static String findRawBearerToken(RequestData request, ContainerRequestContext requestContext) {
    String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (authHeader != null) {
      // commented to avoid sensitive header value being written to logs
      //LOG.trace("Recieved Authorization header with value: " + authHeader + "; trying bearer token validation.");
      return OAuthClient.getTokenFromAuthHeader(authHeader);
    }
    // otherwise try Authorization cookie
    Cookie cookie = requestContext.getCookies().get(HttpHeaders.AUTHORIZATION);
    return cookie == null ? null : cookie.getValue();
  }

}
