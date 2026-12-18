package org.gusdb.wdk.service.service;

import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import org.glassfish.jersey.server.ExtendedResourceContext;
import org.glassfish.jersey.server.model.Resource;
import org.glassfish.jersey.server.model.ResourceMethod;

import java.util.ArrayList;
import java.util.List;

@Path("/docs/routes")
public class JerseyPathsService extends AbstractWdkService {

  @Context
  private ExtendedResourceContext resourceContext;

  @GET
  @Produces(MediaType.TEXT_PLAIN)
  public String listRoutes() {
    this.assertAdmin();
    List<String> routes = new ArrayList<>();
    for (Resource r : resourceContext.getResourceModel().getResources()) {
      collect(r, "", routes);
    }
    return String.join("\n", routes);
  }

  private void collect(Resource resource, String basePath, List<String> out) {
    String path = join(basePath, resource.getPath());

    for (ResourceMethod m : resource.getResourceMethods()) {
      out.add(m.getHttpMethod() + " " + path);
    }
    // Sub-resource locators: the target is resolved at runtime, so it can't be listed statically
    if (resource.getResourceLocator() != null) {
      out.add("*  " + path + "  (sub-resource locator)");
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
