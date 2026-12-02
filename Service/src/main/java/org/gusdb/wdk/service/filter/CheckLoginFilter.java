package org.gusdb.wdk.service.filter;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

import javax.annotation.Priority;
import javax.ws.rs.ForbiddenException;
import javax.ws.rs.NotAuthorizedException;
import javax.ws.rs.WebApplicationException;
import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerResponseContext;
import javax.ws.rs.core.HttpHeaders;
import javax.ws.rs.core.MultivaluedMap;
import javax.ws.rs.core.NewCookie;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.Response.Status;
import javax.ws.rs.ext.WriterInterceptorContext;

import org.apache.log4j.Logger;
import org.glassfish.jersey.server.ExtendedUriInfo;
import org.gusdb.fgputil.Tuples.TwoTuple;
import org.gusdb.fgputil.web.CookieBuilder;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.oauth2.client.ValidatedToken;
import org.gusdb.wdk.model.Utilities;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.model.WdkModelException;
import org.gusdb.wdk.model.WdkRuntimeException;
import org.gusdb.wdk.model.user.User;
import org.gusdb.wdk.model.user.UserFactory;
import org.gusdb.wdk.service.BearerTokens.TokenStatus;
import org.gusdb.wdk.service.service.SessionService;
import org.gusdb.wdk.service.service.SystemService;

@Priority(250)
public class CheckLoginFilter extends AbstractBookendFilter {

  private static final Logger LOG = Logger.getLogger(CheckLoginFilter.class);

  private static final String TOKEN_COOKIE_VALUE_TO_SET = "tokenCookieValueToSet";

  private static final String LEGACY_WDK_LOGIN_COOKIE_NAME = "wdk_check_auth";

  /*** The following three methods control the default behavior for WDK endpoints ***/

  /**
   * @param path request URL path
   * @return true if no authorization is required and no guest
   * user should be created for this request, else false
   */
  protected boolean isPathToSkip(String path) {
    // skip user check for prometheus metrics requests
    return SystemService.PROMETHEUS_ENDPOINT_PATH.equals(path);
  }

  /**
   * A return value of true indicates a valid bearer token is required; the token
   * may be a guest depending on the value of isGuestUserAllowed().  If false is
   * returned, no token is present, and isGuestUserAllowed() returns true, then a
   * new guest token will be generated for this request and returned to the user.
   *
   * @param path request URL path
   * @return true if a valid bearer token is required on the request, else false
   */
  protected boolean isValidTokenRequired(String path) {
    return false;
  }

  /**
   * A return value of true indicates a guest user is allowed to access this
   * endpoint.  If a sent token is absent and isValidTokenRequired() returns false,
   * a new guest token will be generated for use on this request.
   *
   * @param path request URL path
   * @return true if guests are allowed to access this endpoint, else false
   */
  protected boolean isGuestUserAllowed(String path) {
    return true;
  }

  // client-facing messages when authorization fails
  private static final String MISSING_OR_INVALID_TOKEN = "Valid API Key required for this endpoint.";
  private static final String EXPIRED_TOKEN = "Submitted API Key has expired.";
  private static final String REGISTERED_USERS_ONLY = "This endpoint is only available to registered users, and requires an API key.";

  /**
   * @return additional explanation to be returned with 401/403 responses
   */
  protected String getAdditionalUnauthorizedMessage(WdkModel wdkModel) {
    return "";
  }

  @Override
  protected void onRequestBegin(RequestData request, ExtendedUriInfo uriInfo, WdkModel wdkModel,
      TokenStatus tokenStatus, ContainerRequestContext requestContext) throws IOException {

    // skip endpoints which do not require auth nor a guest user; prevents guests from being unnecessarily created
    String requestPath = requestContext.getUriInfo().getPath();
    if (isPathToSkip(requestPath)) return;

    String rawToken = tokenStatus.isValid()
        ? tokenStatus.getLeft().getTokenValue()
        : tokenStatus.getRight().getRawToken();

    UserFactory factory = wdkModel.getUserFactory();

    try {
      if (tokenStatus.isValid()) {
        ValidatedToken token = tokenStatus.getLeft();
        if (!token.isGuest() || isGuestUserAllowed(requestPath)) {
          User user = factory.convertToUser(token);
          setRequestAttributes(request, token, user);
          LOG.info("Validated successfully.  Request will be processed for " +
              (user.isGuest() ? "guest" : "registered") + " user " + user.getUserId());
        }
        else {
          // valid guest token submitted, but guests disallowed for this path
          throw new ForbiddenException(REGISTERED_USERS_ONLY + getAdditionalUnauthorizedMessage(wdkModel));
        }
      }
      else {

        Function<String,NotAuthorizedException> getNotAuthorizedException = reason ->
          new NotAuthorizedException(Response.status(Status.UNAUTHORIZED)
            .entity(reason + getAdditionalUnauthorizedMessage(wdkModel))
            .build());

        switch(tokenStatus.getRight().getStatus()) {

          case EXPIRED:
            if (isGuestUserAllowed(requestPath)) {
              // token is expired, but a new guest token is allowed to be generated,
              //   which will hopefully inspire them to log back in
              useNewGuest(factory, request, requestPath);
              break;
            }
            else {
              throw getNotAuthorizedException.apply(EXPIRED_TOKEN);
            }

          case INVALID:
            // passed token is invalid; throw 401
            LOG.warn("Received invalid bearer token for auth: " + rawToken);
            throw getNotAuthorizedException.apply(MISSING_OR_INVALID_TOKEN);

          case MISSING:
            // no credentials submitted; check requirements of this path
            if (isValidTokenRequired(requestPath)) {
              LOG.warn("Did not received bearer token as required for path:" + requestPath);
              throw getNotAuthorizedException.apply(MISSING_OR_INVALID_TOKEN);
            }
            // if allowed, automatically create a guest to use on this request
            if (isGuestUserAllowed(requestPath)) {
              useNewGuest(factory, request, requestPath);
              break;
            }
            else {
              // no authentication provided, and guests are disallowed
              throw getNotAuthorizedException.apply(MISSING_OR_INVALID_TOKEN);
            }

          default:
            // this should never happen
            throw new IllegalArgumentException("Unsupported status: " + tokenStatus.getRight().getStatus());
          
        }
      }
    }
    catch (WdkModelException | RuntimeException e) {
      // jax-rs API exceptions map directly to specific response statuses; log any other exceptions
      if (!(e instanceof WebApplicationException))
        LOG.error("Unable to authenticate with Authorization header " + rawToken, e);
      throw e instanceof WdkModelException ? new WdkRuntimeException(e) : (RuntimeException)e;
    }
  }

  private void useNewGuest(UserFactory factory, RequestData request, String requestPath) throws WdkModelException {
    TwoTuple<ValidatedToken,User> guestPair = factory.createUnregisteredUser();
    ValidatedToken token = guestPair.getFirst();
    User user = guestPair.getSecond();
    setRequestAttributes(request, token, user);

    LOG.info("Created new guest user [" + user.getUserId() + "] for request to path: /" + requestPath);

    // set flag indicating that cookies should be added to response containing the new token
    request.setAttribute(TOKEN_COOKIE_VALUE_TO_SET, token.getTokenValue());
  }

  private void setRequestAttributes(RequestData request, ValidatedToken token, User user) {
    // set creds and user on the request object for use by this request's processing
    request.setAttribute(Utilities.CONTEXT_KEY_VALIDATED_TOKEN_OBJECT, token);
    request.setAttribute(Utilities.CONTEXT_KEY_USER_OBJECT, user);
  }

  @Override
  protected void onResponseBegin(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, int httpStatus, ContainerResponseContext response, boolean hasResponseBody) {

    MultivaluedMap<String,Object> headers = response.getHeaders();
    if (request.getAttributeMap().containsKey(TOKEN_COOKIE_VALUE_TO_SET)) {
      String tokenValue = (String)request.getAttribute(TOKEN_COOKIE_VALUE_TO_SET);

      // set cookie value for both Authorization cookie
      NewCookie authCookie = SessionService.getAuthCookie(tokenValue);
      headers.add(HttpHeaders.SET_COOKIE, authCookie.toString());
    }

    // unset legacy WDK check auth cookie in case it is present
    CookieBuilder cookie = new CookieBuilder(LEGACY_WDK_LOGIN_COOKIE_NAME, "");
    cookie.setMaxAge(0);
    cookie.setPath("/");
    headers.add(HttpHeaders.SET_COOKIE, cookie.toJaxRsCookie().toString());
  }

  @Override
  protected void performContentWrite(RequestData request, ExtendedUriInfo uriInfo, WdkModel wdkModel,
      TokenStatus tokenStatus, Optional<Integer> httpStatus, WriterInterceptorContext writerContext) throws IOException {
    // nothing to do here but still need to perform write
    writerContext.proceed();
  }
}
