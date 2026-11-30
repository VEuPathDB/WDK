package org.gusdb.wdk.service.filter;

import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;

import javax.ws.rs.WebApplicationException;
import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerRequestFilter;
import javax.ws.rs.container.ContainerResponseContext;
import javax.ws.rs.container.ContainerResponseFilter;
import javax.ws.rs.core.Configuration;
import javax.ws.rs.core.Context;
import javax.ws.rs.ext.WriterInterceptor;
import javax.ws.rs.ext.WriterInterceptorContext;

import org.apache.log4j.Logger;
import org.glassfish.jersey.server.ContainerRequest;
import org.glassfish.jersey.server.ExtendedUriInfo;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.ServerProperties;
import org.glassfish.jersey.uri.UriTemplate;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.service.BearerTokens.TokenStatus;

public abstract class AbstractBookendFilter implements ContainerRequestFilter, ContainerResponseFilter, WriterInterceptor {

  private static final Logger LOG = Logger.getLogger(AbstractBookendFilter.class);

  @Context
  Configuration config;
  
  private static final String URI_INFO_PROP_KEY = "uriInfo";
  private static final String HTTP_RESPONSE_STATUS_PROP_KEY = "httpResponseStatus";

  protected abstract void onRequestBegin(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, ContainerRequestContext requestContext) throws IOException;

  protected abstract void onResponseBegin(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, int httpStatus, ContainerResponseContext response, boolean hasResponseBody);

  protected abstract void performContentWrite(RequestData request, ExtendedUriInfo uriInfo,
      WdkModel wdkModel, TokenStatus tokenStatus, int httpStatus, WriterInterceptorContext writerContext) throws IOException;

  @Override
  public void filter(ContainerRequestContext requestContext) throws IOException {

    LOG.info("Running filter(ContainerRequestContext): " + getClass().getName());

    RequestData request = RequestPrepFilter.getRequestData(requestContext);

    ExtendedUriInfo uriInfo = ((ContainerRequest)requestContext).getUriInfo();
    request.setAttribute(URI_INFO_PROP_KEY, uriInfo);

    onRequestBegin(
        request,
        uriInfo,
        RequestPrepFilter.getWdkModel(request),
        RequestPrepFilter.getBearerTokenStatus(request),
        requestContext
    );
  }

  void dumpFilters() {
    Stream.concat(config.getClasses().stream(),
                  config.getInstances().stream().map(Object::getClass))
        .forEach(c -> config.getContracts(c).forEach((contract, prio) -> {
            if (contract == ContainerRequestFilter.class
                    || contract == ContainerResponseFilter.class) {
                System.out.printf("%s  %s  priority=%d%n",
                    contract.getSimpleName(), c.getName(), prio);
            }
        }));
  }

  @Override
  public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) throws IOException {

    LOG.info("Running filter(ContainerRequestContext,ContainerResponseContext)" + getClass().getName());

    LOG.info("Dumping Jersey filter configuration");
    ResourceConfig rc = new ResourceConfig()
        .property(ServerProperties.TRACING, "ALL")              // or "ON_DEMAND"
        .property(ServerProperties.TRACING_THRESHOLD, "VERBOSE");
    

    RequestData request = RequestPrepFilter.getRequestData(requestContext);

    // pass along the response status to the interceptor to log after response body is written
    int httpStatus = responseContext.getStatus();
    request.setAttribute(HTTP_RESPONSE_STATUS_PROP_KEY, httpStatus);

    onResponseBegin(
        request,
        (ExtendedUriInfo)request.getAttribute(URI_INFO_PROP_KEY),
        RequestPrepFilter.getWdkModel(request),
        RequestPrepFilter.getBearerTokenStatus(request),
        httpStatus,
        responseContext,
        responseContext.getEntity() != null
    );
  }

  @Override
  public void aroundWriteTo(WriterInterceptorContext writerContext) throws IOException, WebApplicationException {

    RequestData request = RequestPrepFilter.getRequestData(writerContext);

    int httpStatus = (Integer)request.getAttribute(HTTP_RESPONSE_STATUS_PROP_KEY);
    ExtendedUriInfo uriInfo = (ExtendedUriInfo)request.getAttribute(URI_INFO_PROP_KEY);

    performContentWrite(
        request, uriInfo, 
        RequestPrepFilter.getWdkModel(request),
        RequestPrepFilter.getBearerTokenStatus(request),
        httpStatus, writerContext
    );
  }

  protected static String getPathTemplate(ExtendedUriInfo uriInfo) {
    //LOG.info("Trying to find matching template for " + request.getUriInfo().getPath());
    List<UriTemplate> uriTemplates = uriInfo.getMatchedTemplates();
    if (uriTemplates != null && !uriTemplates.isEmpty()) {
      String fullPath = "";
      for (UriTemplate uriTemplate : uriTemplates) {
        fullPath = uriTemplate.getTemplate() + fullPath;
      }
      //LOG.info("Found match: " + fullPath);
      return fullPath;
    }
    else {
      return "<unknown>";
    }
  }
}