package org.gusdb.wdk.service.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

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
    Map<String,List<String>> routes = new HashMap<>();
    for (Resource r : resourceContext.getResourceModel().getResources()) {
      collect(r, "", routes);
    }
    StringBuilder out = new StringBuilder();
    for (Entry<String,List<String>> entry : routes.entrySet()) {
      out.append("\n\n" + entry.getKey() + "\n\n");
      Collections.sort(entry.getValue());
      out.append(String.join("\n", entry.getValue()));
    }
    return out.toString();
  }

  private void collect(Resource resource, String basePath, Map<String,List<String>> out) {
    String path = join(basePath, resource.getPath());

    for (ResourceMethod m : resource.getResourceMethods()) {
      out.computeIfAbsent(m.getHttpMethod(), method -> new ArrayList<>()).add(path);
    }
    // Sub-resource locators: the target is resolved at runtime, so it can't be listed statically
    if (resource.getResourceLocator() != null) {
      out.computeIfAbsent("*", method -> new ArrayList<>()).add(path + " (sub-resource locator)");
    }
    for (Resource child : resource.getChildResources()) {
      collect(child, path, out);
    }
  }

  private String join(String a, String b) {
    if (b == null || b.isEmpty())
      return a.isEmpty() ? "/" : a;
    String s = (a.endsWith("/") ? a.substring(0, a.length() - 1) : a) + (b.startsWith("/") ? b : "/" + b);
    return s;
  }
}
