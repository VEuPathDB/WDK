package org.gusdb.wdk.service.filter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import javax.inject.Inject;
import javax.inject.Provider;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.WebApplicationException;
import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerRequestFilter;
import javax.ws.rs.container.ContainerResponseContext;
import javax.ws.rs.container.ContainerResponseFilter;
import javax.ws.rs.core.Context;
import javax.ws.rs.ext.WriterInterceptor;
import javax.ws.rs.ext.WriterInterceptorContext;

import org.glassfish.grizzly.http.server.Request;
import org.glassfish.jersey.server.ExtendedUriInfo;
import org.glassfish.jersey.uri.UriTemplate;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.wdk.controller.ContextLookup;
import org.gusdb.wdk.model.Utilities;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.model.user.token.BearerTokenFactory;
import org.gusdb.wdk.model.user.token.TokenStatus;

public abstract class AbstractBookendFilter implements ContainerRequestFilter, ContainerResponseFilter, WriterInterceptor {

  private static final String REQUEST_DATA_ATTRIBUTE = RequestData.class.getName();
  private static final String WDK_MODEL_ATTRIBUTE = Utilities.CONTEXT_KEY_WDK_MODEL_OBJECT;
  private static final String BEARER_TOKEN_STATUS_ATTRIBUTE = TokenStatus.class.getName();
  private static final String HTTP_RESPONSE_STATUS_ATTRIBUTE = "wdk-http-response-status";

  @Context
  private ExtendedUriInfo _uriInfo;

  @Context
  private ServletContext _servletContext;

  @Inject
  protected Provider<HttpServletRequest> _servletRequest;

  @Inject
  protected Provider<Request> _grizzlyRequest;

  protected abstract void onRequestBegin(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, ContainerRequestContext requestContext) throws IOException;

  protected abstract void onResponseBegin(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, int httpStatus, ContainerResponseContext response, boolean hasResponseBody);

  protected abstract void performContentWrite(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, Optional<Integer> httpStatus, WriterInterceptorContext writerContext) throws IOException;

  @Override
  public void filter(ContainerRequestContext requestContext) throws IOException {

    RequestData request = getRequestData(requestContext);

    onRequestBegin(
        request,
        _uriInfo,
        getWdkModel(request),
        getBearerTokenStatus(request),
        requestContext
    );
  }

  @Override
  public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) throws IOException {

    RequestData request = getRequestData(requestContext);

    // pass along the response status to the interceptor to log after response body is written
    int httpStatus = responseContext.getStatus();
    request.setAttribute(HTTP_RESPONSE_STATUS_ATTRIBUTE, httpStatus);

    onResponseBegin(
        request,
        _uriInfo,
        getWdkModel(request),
        getBearerTokenStatus(request),
        httpStatus,
        responseContext,
        responseContext.getEntity() != null
    );
  }

  @Override
  public void aroundWriteTo(WriterInterceptorContext writerContext) throws IOException, WebApplicationException {

    RequestData request = getRequestData(writerContext);
    Integer httpStatus = (Integer)request.getAttribute(HTTP_RESPONSE_STATUS_ATTRIBUTE);

    performContentWrite(
        request,
        _uriInfo,
        getWdkModel(request),
        getBearerTokenStatus(request),
        Optional.ofNullable(httpStatus),
        writerContext
    );
  }

  private RequestData getRequestData(ContainerRequestContext requestContext) {
    RequestData requestData = (RequestData)requestContext.getProperty(REQUEST_DATA_ATTRIBUTE);
    if (requestData == null) {
      requestData = ContextLookup.getRequest(_servletRequest.get(), _grizzlyRequest.get());
      requestContext.setProperty(REQUEST_DATA_ATTRIBUTE, requestData);
    }
    return requestData;
  }

  private RequestData getRequestData(WriterInterceptorContext writerContext) {
    RequestData requestData = (RequestData)writerContext.getProperty(REQUEST_DATA_ATTRIBUTE);
    if (requestData == null) {
      requestData = ContextLookup.getRequest(_servletRequest.get(), _grizzlyRequest.get());
      writerContext.setProperty(REQUEST_DATA_ATTRIBUTE, requestData);
    }
    return requestData;
  }

  private WdkModel getWdkModel(RequestData request) {
    WdkModel wdkModel = (WdkModel)request.getAttribute(WDK_MODEL_ATTRIBUTE);
    if (wdkModel == null) {
      wdkModel = ContextLookup.getWdkModel(_servletContext);
      request.setAttribute(WDK_MODEL_ATTRIBUTE, wdkModel);
    }
    return wdkModel;
  }

  private TokenStatus getBearerTokenStatus(RequestData request) {
    TokenStatus tokenStatus = (TokenStatus)request.getAttribute(BEARER_TOKEN_STATUS_ATTRIBUTE);
    if (tokenStatus == null) {
      tokenStatus = new BearerTokenFactory(getWdkModel(request))
          .getBearerTokenStatus(BearerTokenFactory.findRawBearerToken(request));
      request.setAttribute(BEARER_TOKEN_STATUS_ATTRIBUTE, tokenStatus);
    }
    return tokenStatus;
  }

  protected static String getPathTemplate(ExtendedUriInfo uriInfo) {
    //LOG.info("Trying to find matching template for " + request.getUriInfo().getPath());
    if (uriInfo == null) return "<unknown>";
    List<UriTemplate> uriTemplates = uriInfo.getMatchedTemplates();
    if (uriTemplates != null && !uriTemplates.isEmpty()) {
      String fullPath = "";
      for (UriTemplate uriTemplate : uriTemplates) {
        fullPath = uriTemplate.getTemplate() + fullPath;
      }
      // collapse slashes doubled by joining a root template ("/") with its children,
      //   e.g. class @Path("/") + method @Path("users/{id}") yields "//users/{id}"
      fullPath = fullPath.replaceAll("/{2,}", "/");
      return fullPath.isEmpty() ? "<unknown>" : fullPath;
    }
    else {
      return "<unknown>";
    }
  }

}