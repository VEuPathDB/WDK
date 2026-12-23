package org.gusdb.wdk.model.user.token;

import javax.ws.rs.core.HttpHeaders;

import org.gusdb.fgputil.web.RequestData;
import org.gusdb.oauth2.client.OAuthClient;
import org.gusdb.oauth2.client.OAuthConfig;
import org.gusdb.oauth2.client.ValidatedToken;
import org.gusdb.oauth2.exception.ExpiredTokenException;
import org.gusdb.oauth2.exception.InvalidPropertiesException;
import org.gusdb.oauth2.exception.InvalidTokenException;
import org.gusdb.wdk.model.WdkModel;

public class BearerTokenFactory {

  private final OAuthConfig _config;
  private final OAuthClient _client;

  public BearerTokenFactory(WdkModel wdkModel) {
    _config = wdkModel.getModelConfig();
    _client = new OAuthClient(OAuthClient.getTrustManager(wdkModel.getModelConfig()));
  }

  // -------------------------------------------------------------------------
  // methods to manage tokens
  // -------------------------------------------------------------------------

  public ValidatedToken getBearerTokenFromAuthCode(String authCode, String redirectUri) throws InvalidPropertiesException {
    return _client.getBearerTokenFromAuthCode(_config, authCode, redirectUri);
  }

  public ValidatedToken getBearerTokenFromCredentials(String email, String password, String redirectUrl) throws InvalidPropertiesException {
    return _client.getBearerTokenFromUsernamePassword(_config,  email, password, redirectUrl);
  }

  public ValidatedToken validateBearerToken(String rawToken) throws InvalidTokenException, ExpiredTokenException {
    return _client.getValidatedEcdsaSignedToken(_config.getOauthUrl(), rawToken);
  }

  public TokenStatus getBearerTokenStatus(String rawToken) {
    if (rawToken == null) {
      return TokenStatus.unauthenticated(Unauthenticated.missing());
    }
    try {
      return TokenStatus.valid(validateBearerToken(rawToken));
    }
    catch(InvalidTokenException e) {
      return TokenStatus.unauthenticated(Unauthenticated.invalid(rawToken, e));
    }
    catch(ExpiredTokenException e) {
      return TokenStatus.unauthenticated(Unauthenticated.expired(rawToken, e));
    }
  }

  public static String findRawBearerToken(RequestData request) {
    String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (authHeader != null) {
      // commented to avoid sensitive header value being written to logs
      //LOG.trace("Recieved Authorization header with value: " + authHeader + "; trying bearer token validation.");
      return OAuthClient.getTokenFromAuthHeader(authHeader);
    }
    // otherwise try Authorization cookie
    return request.getCookieValue(HttpHeaders.AUTHORIZATION);
  }

}
