package org.gusdb.wdk.service.filter;

import java.io.IOException;
import java.util.Optional;

import javax.annotation.Priority;
import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerResponseContext;
import javax.ws.rs.ext.WriterInterceptorContext;

import org.glassfish.jersey.server.ExtendedUriInfo;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.wdk.model.WdkModel;
import org.gusdb.wdk.service.BearerTokens.TokenStatus;

import io.prometheus.client.Counter;
import io.prometheus.client.Histogram;
import io.prometheus.client.Histogram.Timer;

/**
 * Prometheus Metrics Filter
 * <p>
 * Collects and records metrics data about HTTP requests.  Data collected by
 * this filter is exposed by the <code>/metrics</code> endpoint.
 * </p>
 */
@Priority(120)
public class PrometheusFilter extends AbstractBookendFilter {

  private static final String TIMER_KEY = "prometheusRequestTimer";
  private static final String MATCHED_URL_KEY = "jerseyMatchedUrl";

  private static final double[] REQUEST_TIME_BINS = new double[] {
      0.005, 0.01, 0.1, 0.5, 1, 5, 10, Double.POSITIVE_INFINITY
  };

  private static final Counter REQUEST_COUNTER = Counter.build()
    .name("wdk_http_request_count")
    .help("WDK service request count")
    .labelNames("path", "method", "status")
    .register();

  private static final Histogram REQUEST_TIMER = Histogram.build()
    .name("wdk_http_request_duration")
    .help("WDK service request duration in milliseconds")
    .labelNames("path", "method")
    .buckets(REQUEST_TIME_BINS)
    .register();

  @Override
  protected void onRequestBegin(RequestData request, ExtendedUriInfo uriInfo, WdkModel wdkModel,
      TokenStatus tokenStatus, ContainerRequestContext requestContext) throws IOException {

    // find the matched path template for this request's URL and set on request
    String pathTemplate = getPathTemplate(uriInfo);
    requestContext.setProperty(MATCHED_URL_KEY, pathTemplate);

    // add a timer child as a property on this request
    requestContext.setProperty(TIMER_KEY, REQUEST_TIMER
        .labels(
            pathTemplate,
            request.getMethod().toString())
        .startTimer());
  }

  @Override
  protected void onResponseBegin(RequestData request, ExtendedUriInfo uriInfo, WdkModel wdkModel,
      TokenStatus tokenStatus, int httpStatus, ContainerResponseContext response, boolean hasResponseBody) {
    if (!hasResponseBody) {
      recordRequestComplete(request, Optional.of(httpStatus));
    }
  }

  @Override
  protected void performContentWrite(RequestData request, ExtendedUriInfo uriInfo, WdkModel wdkModel,
      TokenStatus tokenStatus, Optional<Integer> httpStatus, WriterInterceptorContext writerContext) throws IOException {
    try {
      writerContext.proceed();
    }
    finally {
      // record request completion even if write fails
      recordRequestComplete(request, httpStatus);
    }
  }

  public void recordRequestComplete(RequestData request, Optional<Integer> responseStatus) {

    String matchedUrlTemplate = (String)request.removeAttribute(MATCHED_URL_KEY);

    // response filter executes for all responses, but only matched requests were
    //   processed by the request filter above; unmatched requests can be safely ignored
    if (matchedUrlTemplate != null) {

      // retrieve timer child and tell it to report request duration, then remove
      ((Timer)request.removeAttribute(TIMER_KEY)).observeDuration();

      // increment count for requests of this type
      REQUEST_COUNTER
          .labels(
              matchedUrlTemplate,
              request.getMethod().toString(),
              String.valueOf(responseStatus.orElse(-1)))
          .inc();
    }
  }
}
