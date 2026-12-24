package com.grapple.esl.integration;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import com.grapple.esl.common.ApiException;

@ConfigurationProperties("grapple.integration")
public record VusionProperties(
        String apiKey,
        String contentType,
        String allowedHost,
        int timeoutSeconds,
        boolean allowHttp) {
    private static final Pattern FILE_PATH =
            Pattern.compile("/vcloud/v1/stores/([A-Za-z0-9._-]{1,120})/items/files/([^/]+)");

    public URI validateFileEndpoint(String value) {
        URI uri = validateEndpoint(value);
        var route = FILE_PATH.matcher(uri.getRawPath());
        if (!route.matches()
                || uri.getRawQuery() != null
                || ".".equals(route.group(1))
                || "..".equals(route.group(1))) {
            throw ApiException.badRequest(
                    "Use a Vusion store items/files CSV endpoint without query parameters.");
        }
        String filename = uri.getPath().substring(route.start(2));
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".csv")
                || filename.length() <= 4
                || filename.indexOf('/') >= 0
                || filename.indexOf('\\') >= 0
                || filename.indexOf('%') >= 0
                || filename.indexOf('?') >= 0
                || filename.indexOf('#') >= 0
                || filename.codePoints().anyMatch(Character::isISOControl)) {
            throw ApiException.badRequest("Use a valid CSV filename in the Vusion store endpoint.");
        }
        return uri;
    }

    public String vendorStoreId(String value) {
        return validateFileEndpoint(value).getRawPath().split("/")[4].toLowerCase(Locale.ROOT);
    }

    public URI validateEndpoint(String value) {
        try {
            URI uri = URI.create(value);
            boolean validScheme =
                    "https".equalsIgnoreCase(uri.getScheme())
                            || allowHttp && "http".equalsIgnoreCase(uri.getScheme());
            if (!validScheme
                    || uri.getHost() == null
                    || !uri.getHost().equalsIgnoreCase(allowedHost)
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || (!allowHttp && uri.getPort() != -1 && uri.getPort() != 443)) {
                throw ApiException.badRequest(
                        "Use an HTTPS API URL on the configured Vusion host.");
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Invalid Vusion API URL.");
        }
    }
}
