package com.grapple.esl.integration;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import com.grapple.esl.common.ApiException;

@ConfigurationProperties("grapple.integration")
public record VusionProperties(String mode, String apiKey, String contentType, String allowedHost,
                               int timeoutSeconds, boolean allowHttp) {
    public boolean live() { return "live".equalsIgnoreCase(mode); }
    public URI validateEndpoint(String value) {
        try {
            URI uri=URI.create(value);
            boolean validScheme="https".equalsIgnoreCase(uri.getScheme()) || allowHttp && "http".equalsIgnoreCase(uri.getScheme());
            if (!validScheme || uri.getHost()==null || !uri.getHost().equalsIgnoreCase(allowedHost)
                || uri.getUserInfo()!=null || uri.getFragment()!=null || (!allowHttp && uri.getPort()!=-1 && uri.getPort()!=443)) {
                throw ApiException.badRequest("Use an HTTPS API URL on the configured Vusion host.");
            }
            return uri;
        } catch (IllegalArgumentException ex) { throw ApiException.badRequest("Invalid Vusion API URL."); }
    }
}
