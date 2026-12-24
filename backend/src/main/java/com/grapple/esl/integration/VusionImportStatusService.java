package com.grapple.esl.integration;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.store.Store;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class VusionImportStatusService {
    private static final Pattern FILE_ENDPOINT =
            Pattern.compile("(/vcloud/v1/stores/[^/]+)/items/files/[^/]+");
    private final VusionProperties properties;
    private final ObjectMapper json;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public record Rejection(Integer line, String reason) {}

    public record ImportStatus(
            String correlationId,
            String status,
            String recordsStatus,
            Integer records,
            Integer valid,
            Integer invalid,
            Integer ignored,
            Integer created,
            Integer modified,
            Integer deleted,
            String invalidRecords,
            String startedAt,
            String finishedAt,
            List<Rejection> rejections) {
        public String outcome() {
            String recordState =
                    recordsStatus == null ? "" : recordsStatus.toUpperCase(Locale.ROOT);
            String eventState = status == null ? "" : status.toUpperCase(Locale.ROOT);
            if (List.of("FAILURE", "FAILED", "ERROR", "REJECTED").contains(recordState))
                return "Failure";
            if (List.of("FAILURE", "FAILED", "ERROR", "REJECTED").contains(eventState))
                return "Failure";
            if (List.of("FINISHED", "SUCCESS", "COMPLETED").contains(recordState)) {
                if (invalid != null && invalid > 0)
                    return valid != null && valid > 0 ? "Partial success" : "Failure";
                if (valid != null && invalid != null && invalid == 0) return "Success";
            }
            return "Processing";
        }

        public boolean complete() {
            return !"Processing".equals(outcome());
        }
    }

    public VusionImportStatusService(VusionProperties properties, ObjectMapper json) {
        this.properties = properties;
        this.json = json;
    }

    public ImportStatus check(Store store, String uploadResponse) {
        return check(store.apiUrl(), uploadResponse);
    }

    public ImportStatus check(String apiUrl, String uploadResponse) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw ApiException.badRequest("The shared Vusion API key is not configured.");
        }
        if (apiUrl == null || apiUrl.isBlank()) {
            throw ApiException.badRequest("This store has no Vusion API URL.");
        }
        UUID correlationId;
        try {
            correlationId =
                    UUID.fromString(json.readTree(uploadResponse).path("correlationId").asText());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("This upload has no Vusion correlation ID.");
        }
        URI endpoint = properties.validateFileEndpoint(apiUrl);
        var route = FILE_ENDPOINT.matcher(endpoint.getRawPath());
        if (!route.matches()) {
            throw ApiException.badRequest(
                    "The store URL does not support a VCloud import status lookup.");
        }
        URI event =
                properties.validateEndpoint(
                        endpoint.resolve(route.group(1) + "/events/" + correlationId).toString());
        HttpRequest request =
                HttpRequest.newBuilder(event)
                        .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                        .header("Ocp-Apim-Subscription-Key", properties.apiKey())
                        .header("Accept", "application/json")
                        .GET()
                        .build();
        var pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            var response = pending.get(properties.timeoutSeconds(), TimeUnit.SECONDS);
            if (response.statusCode() != 200) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "Vusion status lookup returned HTTP " + response.statusCode() + ".");
            }
            JsonNode result =
                    json.readTree(response.body().replace(properties.apiKey(), "[redacted]"));
            if (!correlationId.toString().equals(result.path("correlationId").asText())) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY, "Vusion returned an unexpected correlation ID.");
            }
            JsonNode records = result.path("records");
            JsonNode modifications = result.path("statistics").path("items").path("modification");
            JsonNode invalidRecords = records.path("invalidRecords");
            List<Rejection> rejections = new ArrayList<>();
            if (invalidRecords.isArray()) {
                for (JsonNode record : invalidRecords) {
                    rejections.add(
                            new Rejection(
                                    count(record, "recordNumber"),
                                    record.path("errorMessage")
                                            .asText("Record rejected by Vusion.")
                                            .trim()));
                }
            }
            return new ImportStatus(
                    correlationId.toString(),
                    result.path("status").asText("UNKNOWN"),
                    records.path("status").asText("UNKNOWN"),
                    count(records, "count"),
                    count(records, "valid"),
                    count(records, "invalid"),
                    count(records, "ignored"),
                    count(modifications, "created"),
                    count(modifications, "modified"),
                    count(modifications, "deleted"),
                    invalidRecords.isArray() && !invalidRecords.isEmpty()
                            ? invalidRecords.toString()
                            : null,
                    text(records, "startDate"),
                    text(records, "endDate"),
                    List.copyOf(rejections));
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Vusion status lookup was interrupted.");
        } catch (Exception ex) {
            pending.cancel(true);
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to read the Vusion processing status. Try again shortly.");
        }
    }

    private String text(JsonNode node, String field) {
        return node.path(field).isTextual() ? node.path(field).asText() : null;
    }

    private Integer count(JsonNode node, String field) {
        return node.path(field).isIntegralNumber() ? node.path(field).asInt() : null;
    }
}
