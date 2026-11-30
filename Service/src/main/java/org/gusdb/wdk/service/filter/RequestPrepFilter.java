package org.gusdb.wdk.service.filter;

import java.io.IOException;

import javax.annotation.Priority;
import javax.inject.Inject;
import javax.inject.Provider;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerRequestFilter;
import javax.ws.rs.core.Context;
import javax.ws.rs.ext.WriterInterceptorContext;

import org.apache.log4j.Logger;
import org.glassfish.grizzly.http.server.Request;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.wdk.controller.ContextLookup;
import org.gusdb.wdk.model.Utilities;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.service.BearerTokens;
import org.gusdb.wdk.service.BearerTokens.TokenStatus;

/**
 * Creates RequestData facade, fetches WDK model from context, and reads bearer token
 * from request, evaluating it for validity and expiration.  Then sets these objects as
 * request properties for later access (does not reject anything).
 */
@Priority(50)
public class RequestPrepFilter implements ContainerRequestFilter {

  private static final Logger LOG = Logger.getLogger(RequestPrepFilter.class);

  public static final String REQUEST_DATA_ATTRIBUTE = "requestData";
  public static final String WDK_MODEL_ATTRIBUTE = Utilities.CONTEXT_KEY_WDK_MODEL_OBJECT;
  public static final String BEARER_TOKEN_STATUS_ATTRIBUTE = "bearerTokenStatus";

  @Context
  private ServletContext _servletContext;

  @Inject
  protected Provider<HttpServletRequest> _servletRequest;

  @Inject
  protected Provider<Request> _grizzlyRequest;

  @Override
  public void filter(ContainerRequestContext requestContext) throws IOException {

    LOG.info("Running RequestPrepFilter");

    WdkModel wdkModel = ContextLookup.getWdkModel(_servletContext);

    RequestData request = ContextLookup.getRequest(_servletRequest.get(), _grizzlyRequest.get());
    LOG.info("Found request to be: " + request);

    TokenStatus tokenStatus = BearerTokens.getBearerTokenStatus(
        BearerTokens.findRawBearerToken(request, requestContext), wdkModel);

    // set commonly used objects on request for later access
    request.setAttribute(WDK_MODEL_ATTRIBUTE, wdkModel);
    request.setAttribute(REQUEST_DATA_ATTRIBUTE, request);
    request.setAttribute(BEARER_TOKEN_STATUS_ATTRIBUTE, tokenStatus);
  }

  public static RequestData getRequestData(ContainerRequestContext requestContext) {
    return (RequestData)requestContext.getProperty(REQUEST_DATA_ATTRIBUTE);
  }

  public static RequestData getRequestData(WriterInterceptorContext writerContext) {
    return (RequestData)writerContext.getProperty(REQUEST_DATA_ATTRIBUTE);
  }

  public static WdkModel getWdkModel(RequestData request) {
    return (WdkModel)request.getAttribute(WDK_MODEL_ATTRIBUTE);
  }

  public static TokenStatus getBearerTokenStatus(RequestData request) {
    return (TokenStatus)request.getAttribute(BEARER_TOKEN_STATUS_ATTRIBUTE);
  }

}
