package com.grapple.esl.integration;

import com.grapple.esl.store.Store;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

@Component
public class HttpVusionGateway implements CsvGateway {
    private static final int RESPONSE_LIMIT = 65536;
    private final VusionProperties properties;
    private final HttpClient client;

    public HttpVusionGateway(VusionProperties properties) {
        this.properties = properties;
        this.client =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(10))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
    }

    @Override
    public IntegrationResult submit(Store store, byte[] csv) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            return new IntegrationResult(
                    "Failed", null, "", "The shared Vusion API key is not configured.", "live");
        }
        if (store.apiUrl() == null || store.apiUrl().isBlank()) {
            return new IntegrationResult(
                    "Failed", null, "", "This store has no Vusion API URL.", "live");
        }
        URI endpoint = properties.validateFileEndpoint(store.apiUrl());
        HttpRequest request =
                HttpRequest.newBuilder(endpoint)
                        .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                        .header("Ocp-Apim-Subscription-Key", properties.apiKey())
                        .header("Content-Type", properties.contentType())
                        .header("Accept", "application/json, text/plain, */*")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(csv))
                        .build();
        var pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            HttpResponse<byte[]> response =
                    pending.get(properties.timeoutSeconds(), TimeUnit.SECONDS);
            byte[] bytes = response.body();
            String body =
                    new String(
                            bytes,
                            0,
                            Math.min(bytes.length, RESPONSE_LIMIT),
                            StandardCharsets.UTF_8);
            if (bytes.length > RESPONSE_LIMIT) body += " [truncated]";
            body = body.replace(properties.apiKey(), "[redacted]");
            int status = response.statusCode();
            String outcome =
                    status >= 200 && status < 300
                            ? "Accepted"
                            : status >= 500 ? "Unknown" : "Rejected";
            return new IntegrationResult(
                    outcome, status, body, "Vusion API returned HTTP " + status, "live");
        } catch (InterruptedException ex) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            return new IntegrationResult(
                    "Unknown",
                    null,
                    "",
                    "The request was interrupted; the vendor outcome is unknown.",
                    "live");
        } catch (ExecutionException | TimeoutException ex) {
            pending.cancel(true);
            return new IntegrationResult(
                    "Unknown",
                    null,
                    "",
                    "No complete response was received; verify the vendor outcome before retrying.",
                    "live");
        }
    }
}
