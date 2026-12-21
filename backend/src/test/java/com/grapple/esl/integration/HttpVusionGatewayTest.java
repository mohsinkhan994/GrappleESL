package com.grapple.esl.integration;

import com.grapple.esl.store.Store;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HttpVusionGatewayTest {
    @Test void postsExactCsvToStoreUrlUsingSharedSubscriptionKeyAndCapturesResponse() throws Exception {
        byte[] csv="\uFEFFIten Code,Dish Name,Calories\r\n111,\"Food, test\",340\r\n".getBytes(StandardCharsets.UTF_8);
        AtomicReference<byte[]> received=new AtomicReference<>();
        AtomicReference<String> method=new AtomicReference<>(),key=new AtomicReference<>(),type=new AtomicReference<>();
        HttpServer stub=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        stub.createContext("/store-a/items/files/menu.csv",exchange->{
            method.set(exchange.getRequestMethod());
            key.set(exchange.getRequestHeaders().getFirst("Ocp-Apim-Subscription-Key"));
            type.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            received.set(exchange.getRequestBody().readAllBytes());
            byte[] body="{\"job\":\"123\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(202,body.length);exchange.getResponseBody().write(body);exchange.close();
        });
        stub.createContext("/store-b/items/files/menu.csv",exchange->{
            byte[] body="{\"error\":\"invalid\",\"key\":\"test-only-key\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(422,body.length);exchange.getResponseBody().write(body);exchange.close();
        });
        stub.start();
        try {
            String base="http://127.0.0.1:"+stub.getAddress().getPort();
            HttpVusionGateway gateway=new HttpVusionGateway(new VusionProperties("live","test-only-key","application/octet-stream","127.0.0.1",3,true));
            var accepted=gateway.submit(new Store("a","c","Company","A",base+"/store-a/items/files/menu.csv","now"),csv,"accepted");
            assertEquals("Accepted",accepted.status());assertEquals(202,accepted.httpStatus());assertEquals("{\"job\":\"123\"}",accepted.responseBody());
            assertEquals("POST",method.get());assertEquals("test-only-key",key.get());assertEquals("application/octet-stream",type.get());assertArrayEquals(csv,received.get());
            var rejected=gateway.submit(new Store("b","c","Company","B",base+"/store-b/items/files/menu.csv","now"),csv,"accepted");
            assertEquals("Rejected",rejected.status());assertEquals(422,rejected.httpStatus());assertTrue(rejected.responseBody().contains("invalid"));assertFalse(rejected.responseBody().contains("test-only-key"));
        } finally {stub.stop(0);}
    }

    @Test void refusesUnapprovedHostAndMissingCredentials() {
        var config=new VusionProperties("live","","application/octet-stream","api-eu.vusion.io",3,false);
        assertThrows(RuntimeException.class,()->config.validateEndpoint("https://example.com/"));
        var result=new HttpVusionGateway(config).submit(new Store("a","c","Company","A","https://api-eu.vusion.io/menu.csv","now"),new byte[]{1},"");
        assertEquals("Failed",result.status());assertNull(result.httpStatus());
    }
}
