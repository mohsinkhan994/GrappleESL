package com.grapple.esl.integration;

import com.grapple.esl.store.Store;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class VusionImportStatusServiceTest {
    @Test void checksExistingImportWithReadOnlyRequestAndReportsVendorCounts() throws Exception {
        String id = "00000000-0000-4000-8000-000000000001";
        AtomicReference<String> method = new AtomicReference<>(), key = new AtomicReference<>();
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/vcloud/v1/stores/test-store/events/" + id, exchange -> {
            method.set(exchange.getRequestMethod());
            key.set(exchange.getRequestHeaders().getFirst("Ocp-Apim-Subscription-Key"));
            byte[] body = ("{\"correlationId\":\"" + id + "\",\"status\":\"SUCCESS\",\"records\":{\"status\":\"FINISHED\",\"count\":2,\"valid\":2,\"invalid\":0},"
                + "\"statistics\":{\"items\":{\"modification\":{\"created\":0,\"modified\":0,\"deleted\":0}}}}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        stub.start();
        try {
            String base = "http://127.0.0.1:" + stub.getAddress().getPort();
            var service = new VusionImportStatusService(new VusionProperties("test-key", "application/octet-stream", "127.0.0.1", 3, true), new ObjectMapper());
            var store = new Store("test-store", "c", "Company", "Store", base + "/vcloud/v1/stores/test-store/items/files/menu.csv", "now");
            var result = service.check(store, "{\"correlationId\":\"" + id + "\"}");
            assertEquals("GET", method.get());
            assertEquals("test-key", key.get());
            assertEquals("SUCCESS", result.status());
            assertEquals("FINISHED", result.recordsStatus());
            assertEquals(2, result.valid());
            assertEquals(0, result.modified());
        } finally { stub.stop(0); }
    }
}
