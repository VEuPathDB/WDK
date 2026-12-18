package org.gusdb.wdk.errors;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.gusdb.fgputil.collection.ReadOnlyHashMap;
import org.gusdb.fgputil.collection.ReadOnlyMap;
import org.gusdb.fgputil.web.HttpMethod;
import org.gusdb.fgputil.web.RequestData;
import org.gusdb.fgputil.web.RequestSnapshot;
import org.gusdb.fgputil.web.SessionProxy;
import org.gusdb.wdk.model.WdkModel;

public class EmptyRequestSnapshot extends RequestSnapshot {

  public EmptyRequestSnapshot(WdkModel wdkModel) {
    super(new RequestData() {

      @Override
      public String getNoContextUri() {
        return null;
      }

      @Override
      public String getContextUri() {
        return null;
      }

      @Override
      public String getQueryString() {
        return null;
      }

      @Override
      public HttpMethod getMethod() {
        return null;
      }

      @Override
      public Map<String, List<String>> getRequestParamMap() {
        return Collections.emptyMap();
      }

      @Override
      public SessionProxy getSession() {
        return null;
      }

      @Override
      public ReadOnlyMap<String, Object> getAttributeMap() {
        return new ReadOnlyHashMap<>(Collections.emptyMap());
      }

      @Override
      public Object getAttribute(String name) {
        return null;
      }

      @Override
      public void setAttribute(String name, Object value) {
        // no-op
      }

      @Override
      public Object removeAttribute(String name) {
        return null;
      }

      @Override
      public String getUserAgent() {
        return null;
      }

      @Override
      public String getReferrer() {
        return null;
      }

      @Override
      public String getHeader(String name) {
        return null;
      }

      @Override
      public String getCookieValue(String name) {
        return null;
      }

      @Override
      public String getServerName() {
        String localhostProp = wdkModel.getProperties().get("LOCALHOST");
        if (localhostProp == null) return "localhost";
        String domain = URI.create(localhostProp).getHost();
        String[] domainParts = domain.split("\\.");
        return domainParts.length < 3 ? domain :
          domainParts[domainParts.length - 2] + "." + domainParts[domainParts.length - 1];
      }

      @Override
      public String getRemoteHost() {
        return null;
      }

      @Override
      public String getRemoteIpAddress() {
        return null;
      }
      
    });
  }

}
