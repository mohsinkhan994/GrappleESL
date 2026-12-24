package com.grapple.esl.auth;

import static org.junit.jupiter.api.Assertions.*;

import com.grapple.esl.GrappleEslApplication;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "GRAPPLE_ESL_TEST_DB_URL", matches = ".+")
class ProductionWorkflowDatabaseTest {
    private static final String ORIGIN = "https://grapple.example.test";
    private static final String ADMIN_EMAIL = "first-admin@example.test";
    private static final String EMPLOYEE_EMAIL = "viewer@example.test";
    private static final String INITIAL_PASSWORD = "only-for-local-testing-1";
    private static final String NEW_PASSWORD = "only-for-local-testing-2";
    private static final String CORRELATION_ID = "00000000-0000-4000-8000-000000000091";
    private static final String VUSION_ROUTE = "/vcloud/v1/stores/test-store";
    private static final String CSV = "Item Code,Price,Extra\r\n001,7.25,Dynamic value\r\n";

    @TempDir Path temp;

    @Test
    void provisionsOnceAndExercisesRegistrationPasswordRotationAndPublishing() throws Exception {
        String schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        String databaseUrl = System.getenv("GRAPPLE_ESL_TEST_DB_URL");
        String databaseUser = System.getenv("GRAPPLE_ESL_TEST_DB_USER");
        String databasePassword = System.getenv("GRAPPLE_ESL_TEST_DB_PASSWORD");
        String scopedUrl =
                databaseUrl + (databaseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        var jdbc =
                new JdbcTemplate(
                        new DriverManagerDataSource(databaseUrl, databaseUser, databasePassword));
        var uploaded = new AtomicReference<byte[]>();
        var ready = new AtomicBoolean();
        HttpServer stub = createVusionStub(uploaded, ready);
        List<String> settings =
                List.of(
                        "--spring.datasource.url=" + scopedUrl,
                        "--spring.datasource.username=" + databaseUser,
                        "--spring.datasource.password=" + databasePassword,
                        "--spring.flyway.default-schema=" + schema,
                        "--grapple.jwt-secret=local-test-signing-secret-with-32-bytes",
                        "--grapple.auth.public-origin=" + ORIGIN,
                        "--grapple.integration.allowed-host=127.0.0.1",
                        "--grapple.integration.allow-http=true",
                        "--grapple.integration.api-key=stub-key",
                        "--grapple.integration.status-poll-ms=3600000",
                        "--server.address=127.0.0.1",
                        "--server.port=0");

        try {
            Path passwordFile =
                    Files.writeString(temp.resolve("password"), INITIAL_PASSWORD + "\n");
            provision(settings, ADMIN_EMAIL, passwordFile);
            Files.writeString(passwordFile, NEW_PASSWORD + "\n");
            provision(settings, "repeat@example.test", passwordFile);

            try (var context = start(settings, "prod")) {
                int port = ((WebServerApplicationContext) context).getWebServer().getPort();
                var api = new TestApi(port);
                String admin = api.login(ADMIN_EMAIL, INITIAL_PASSWORD);
                api.request(
                        "POST", "/auth/login", null, credentials(ADMIN_EMAIL, NEW_PASSWORD), 401);
                assertEquals(1, api.request("GET", "/users", admin, null, 200).size());
                assertTrue(
                        api.request("GET", "/workspace?compact=true", admin, null, 200)
                                .get("stores")
                                .isEmpty());

                String company = registerAndApprove(api, admin);
                String endpoint =
                        "http://127.0.0.1:"
                                + stub.getAddress().getPort()
                                + VUSION_ROUTE
                                + "/items/files/menu.csv";
                api.request(
                        "POST",
                        "/companies/" + company + "/stores",
                        admin,
                        Map.of("id", "store-one", "name", "Store One", "apiUrl", endpoint),
                        200);

                verifyPasswordChange(api, admin, company);
                verifyPublishing(api, admin, uploaded, ready);
            }
        } finally {
            stub.stop(0);
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    private void provision(List<String> settings, String email, Path passwordFile) {
        var command = new ArrayList<>(settings);
        command.add("--GRAPPLE_ESL_INITIAL_ADMIN_NAME=First Administrator");
        command.add("--GRAPPLE_ESL_INITIAL_ADMIN_EMAIL=" + email);
        command.add("--GRAPPLE_ESL_INITIAL_ADMIN_PASSWORD_FILE=" + passwordFile);
        try (var context = start(command, "prod", "provision-admin")) {
            assertFalse(context instanceof WebServerApplicationContext);
        }
    }

    private ConfigurableApplicationContext start(List<String> settings, String... profiles) {
        return new SpringApplicationBuilder(GrappleEslApplication.class)
                .profiles(profiles)
                .run(settings.toArray(String[]::new));
    }

    private String registerAndApprove(TestApi api, String admin) throws Exception {
        String applicant = "applicant@example.test";
        api.request(
                "POST",
                "/auth/register",
                null,
                registration("Applicant Co", "CR123", applicant),
                201);
        api.request("POST", "/auth/login", null, credentials(applicant, INITIAL_PASSWORD), 403);
        api.request(
                "POST",
                "/auth/register",
                null,
                registration("Rolled Back Co", "CR456", applicant),
                409);

        JsonNode companies =
                api.request("GET", "/workspace?compact=true", admin, null, 200).get("companies");
        assertEquals(
                1, companies.size(), "Duplicate registration should roll back the company insert");
        String company = companies.get(0).get("id").asText();
        api.request(
                "PATCH",
                "/companies/" + company + "/review",
                admin,
                Map.of("decision", "approved"),
                200);
        String companyAdmin = api.login(applicant, INITIAL_PASSWORD);
        api.request("GET", "/workspace", companyAdmin, null, 200);
        return company;
    }

    private void verifyPasswordChange(TestApi api, String admin, String company) throws Exception {
        api.request(
                "POST",
                "/users",
                admin,
                Map.of(
                        "name",
                        "Store Viewer",
                        "email",
                        EMPLOYEE_EMAIL,
                        "password",
                        INITIAL_PASSWORD,
                        "role",
                        "viewer",
                        "companyId",
                        company,
                        "storeId",
                        "store-one"),
                200);
        String firstSession = api.login(EMPLOYEE_EMAIL, INITIAL_PASSWORD);
        String secondSession = api.login(EMPLOYEE_EMAIL, INITIAL_PASSWORD);
        Map<String, String> change =
                Map.of("currentPassword", INITIAL_PASSWORD, "newPassword", NEW_PASSWORD);

        api.request("POST", "/auth/password", null, change, 401);
        api.request(
                "POST",
                "/auth/password",
                firstSession,
                Map.of("currentPassword", "incorrect", "newPassword", NEW_PASSWORD),
                400);
        api.request("GET", "/auth/session", firstSession, null, 204);
        HttpResponse<String> changed =
                api.send("POST", "/auth/password", firstSession, change, 204);
        assertTrue(changed.headers().firstValue("Set-Cookie").orElseThrow().contains("Max-Age=0"));

        api.request("GET", "/auth/session", firstSession, null, 401);
        api.request("GET", "/auth/session", secondSession, null, 401);
        api.request(
                "POST", "/auth/login", null, credentials(EMPLOYEE_EMAIL, INITIAL_PASSWORD), 401);
        String replacement = api.login(EMPLOYEE_EMAIL, NEW_PASSWORD);
        api.request("GET", "/auth/session", replacement, null, 204);
        api.request("POST", "/auth/logout", replacement, null, 204);
        api.request("GET", "/auth/session", replacement, null, 401);
        assertTrue(api.request("GET", "/audit", admin, null, 200).isEmpty());
    }

    private void verifyPublishing(
            TestApi api, String admin, AtomicReference<byte[]> uploaded, AtomicBoolean ready)
            throws Exception {
        JsonNode preview = api.upload("/products/preview", admin, CSV);
        assertEquals(1, preview.get("count").asInt());
        assertEquals("Extra", preview.get("headers").get(2).asText());
        assertNull(uploaded.get());
        assertTrue(api.request("GET", "/audit", admin, null, 200).isEmpty());

        JsonNode submission = api.upload("/stores/store-one/products/import", admin, CSV);
        assertEquals("Accepted", submission.get("status").asText());
        assertArrayEquals(CSV.getBytes(StandardCharsets.UTF_8), uploaded.get());
        assertTrue(
                api.request("GET", "/products/export?store=store-one", admin, null, 200).isEmpty());

        ready.set(true);
        String auditId = submission.get("id").asText();
        api.request("GET", "/audit/" + auditId + "/vusion-status", admin, null, 200);
        JsonNode products =
                api.request("GET", "/products/export?store=store-one", admin, null, 200);
        assertEquals("Dynamic value", products.get(0).get("data").get("Extra").asText());
        JsonNode audit = api.request("GET", "/audit/" + auditId, admin, null, 200);
        assertEquals("applied", audit.get("catalogueStatus").asText());
    }

    private static Map<String, String> credentials(String email, String password) {
        return Map.of("email", email, "password", password);
    }

    private static Map<String, Object> registration(String name, String cr, String email) {
        return Map.of(
                "company",
                Map.of(
                        "name",
                        name,
                        "commercialRegistrationNumber",
                        cr,
                        "registeredAddress",
                        "Doha",
                        "contactPhone",
                        "+974 5555 1234",
                        "contactEmail",
                        email),
                "adminName",
                "Company Applicant",
                "adminEmail",
                email,
                "password",
                INITIAL_PASSWORD);
    }

    private HttpServer createVusionStub(AtomicReference<byte[]> uploaded, AtomicBoolean ready)
            throws IOException {
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext(
                VUSION_ROUTE + "/items/files/menu.csv",
                exchange -> {
                    try (exchange) {
                        if (!authorizedStubRequest(exchange, "POST")) return;
                        uploaded.set(exchange.getRequestBody().readAllBytes());
                        reply(exchange, "{\"correlationId\":\"" + CORRELATION_ID + "\"}");
                    }
                });
        stub.createContext(
                VUSION_ROUTE + "/events/" + CORRELATION_ID,
                exchange -> {
                    try (exchange) {
                        if (!authorizedStubRequest(exchange, "GET")) return;
                        String records =
                                ready.get()
                                        ? "{\"status\":\"FINISHED\",\"count\":1,\"valid\":1,\"invalid\":0}"
                                        : "{\"status\":\"IN_PROGRESS\",\"count\":1}";
                        reply(
                                exchange,
                                "{\"correlationId\":\""
                                        + CORRELATION_ID
                                        + "\",\"status\":\"SUCCESS\",\"records\":"
                                        + records
                                        + "}");
                    }
                });
        stub.start();
        return stub;
    }

    private boolean authorizedStubRequest(HttpExchange exchange, String method) throws IOException {
        if (method.equals(exchange.getRequestMethod())
                && "stub-key"
                        .equals(
                                exchange.getRequestHeaders()
                                        .getFirst("Ocp-Apim-Subscription-Key"))) {
            return true;
        }
        exchange.sendResponseHeaders(400, -1);
        return false;
    }

    private void reply(HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }

    private static class TestApi {
        private final HttpClient client = HttpClient.newHttpClient();
        private final ObjectMapper json = new ObjectMapper();
        private final String base;

        TestApi(int port) {
            base = "http://127.0.0.1:" + port + "/api";
        }

        String login(String email, String password) throws Exception {
            String cookie =
                    send("POST", "/auth/login", null, credentials(email, password), 200)
                            .headers()
                            .firstValue("Set-Cookie")
                            .orElseThrow();
            assertTrue(cookie.contains("Secure"));
            assertTrue(cookie.contains("HttpOnly"));
            return cookie.split(";", 2)[0].split("=", 2)[1];
        }

        JsonNode request(String method, String path, String token, Object body, int expected)
                throws Exception {
            return json.readTree(send(method, path, token, body, expected).body());
        }

        HttpResponse<String> send(
                String method, String path, String token, Object body, int expected)
                throws Exception {
            var builder = requestBuilder(path, token).header("Content-Type", "application/json");
            var payload =
                    body == null
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            return execute(builder.method(method, payload).build(), expected);
        }

        JsonNode upload(String path, String token, String csv) throws Exception {
            String body =
                    "--grapple-test\r\n"
                            + "Content-Disposition: form-data; name=\"file\"; filename=\"menu.csv\"\r\n"
                            + "Content-Type: text/csv\r\n\r\n"
                            + csv
                            + "\r\n--grapple-test--\r\n";
            var request =
                    requestBuilder(path, token)
                            .header("Content-Type", "multipart/form-data; boundary=grapple-test")
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build();
            return json.readTree(execute(request, 200).body());
        }

        private HttpRequest.Builder requestBuilder(String path, String token) {
            var builder =
                    HttpRequest.newBuilder(URI.create(base + path))
                            .timeout(Duration.ofSeconds(10))
                            .header("Origin", ORIGIN);
            if (token != null) builder.header("Authorization", "Bearer " + token);
            return builder;
        }

        private HttpResponse<String> execute(HttpRequest request, int expected) throws Exception {
            var result = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(
                    expected,
                    result.statusCode(),
                    () -> request.method() + " " + request.uri().getPath() + ": " + result.body());
            return result;
        }
    }
}
