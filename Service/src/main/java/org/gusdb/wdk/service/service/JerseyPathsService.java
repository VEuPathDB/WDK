package org.gusdb.wdk.service.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;

import org.glassfish.jersey.server.ExtendedResourceContext;
import org.glassfish.jersey.server.model.Resource;
import org.glassfish.jersey.server.model.ResourceMethod;

@Path("/docs/routes")
public class JerseyPathsService extends AbstractWdkService {

  @Context
  private ExtendedResourceContext resourceContext;

  @GET
  @Produces(MediaType.TEXT_PLAIN)
  public String listRoutes() {
    this.assertAdmin();
    Map<String,Set<String>> routes = new HashMap<>();
    for (Resource r : resourceContext.getResourceModel().getResources()) {
      collect(r, "", routes);
    }
    StringBuilder out = new StringBuilder();
    for (Entry<String,Set<String>> entry : routes.entrySet()) {
      if ("OPTIONS".equals(entry.getKey())) continue;
      out.append("\n\n" + entry.getKey() + "\n\n");
      List<String> sorted = new ArrayList<>(entry.getValue());
      Collections.sort(sorted);
      out.append(String.join("\n", sorted));
    }
    return out.toString();
  }

  private void collect(Resource resource, String basePath, Map<String,Set<String>> out) {
    String path = join(basePath, resource.getPath());

    for (ResourceMethod m : resource.getResourceMethods()) {
      addRoute(m.getHttpMethod(), path, out);
    }
    // Sub-resource locators: the target is resolved at runtime, so it can't be listed statically
    if (resource.getResourceLocator() != null) {
      addRoute("*", path + " (sub-resource locator)", out);
    }
    for (Resource child : resource.getChildResources()) {
      collect(child, path, out);
    }
  }

  private void addRoute(String httpMethod, String path, Map<String, Set<String>> out) {
    out.computeIfAbsent(httpMethod, m -> new HashSet<>()).add(path.trim());
  }

  private String join(String a, String b) {
    if (b == null || b.isEmpty())
      return a.isEmpty() ? "/" : a;
    String s = (a.endsWith("/") ? a.substring(0, a.length() - 1) : a) + (b.startsWith("/") ? b : "/" + b);
    return s;
  }
}
