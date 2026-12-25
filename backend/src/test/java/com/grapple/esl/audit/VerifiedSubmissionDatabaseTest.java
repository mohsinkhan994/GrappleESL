package com.grapple.esl.audit;

import com.grapple.esl.auth.*;
import com.grapple.esl.company.*;
import com.grapple.esl.integration.*;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import com.grapple.esl.product.*;
import com.grapple.esl.store.*;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "GRAPPLE_ESL_TEST_DB_URL", matches = ".+")
class VerifiedSubmissionDatabaseTest {
    private VusionStatusMonitor monitor;

    @AfterEach
    void closeMonitor() {
        if (monitor != null) monitor.close();
    }

    @Test
    void holdsStoreUntilVerifiedAndRecoversUncertainSubmissions() throws Exception {
        String schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("GRAPPLE_ESL_TEST_DB_URL");
        var ds =
                new DriverManagerDataSource(
                        url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema,
                        System.getenv("GRAPPLE_ESL_TEST_DB_USER"),
                        System.getenv("GRAPPLE_ESL_TEST_DB_PASSWORD"));
        var jdbc = new JdbcTemplate(ds);
        var flyway = Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).load();
        Flyway.configure()
                .dataSource(ds)
                .schemas(schema)
                .defaultSchema(schema)
                .target("4")
                .load()
                .migrate();
        try {
            var json = new ObjectMapper();
            var tx = new TransactionTemplate(new JdbcTransactionManager(ds));
            var companies = new CompanyRepository(jdbc);
            var stores = new StoreRepository(jdbc);
            var users = new UserRepository(jdbc);
            var products = new ProductRepository(jdbc, json);
            var audits = new AuditRepository(jdbc, json);
            var access = new AccessService(users, stores, companies);
            var audit = new AuditService(audits, companies);
            String now = "2026-01-01T00:00:00Z";
            companies.insert(new Company("c", "Company", now));
            Store store =
                    new Store(
                            "s",
                            "c",
                            "Company",
                            "Store",
                            "https://api-eu.vusion.io/vcloud/v1/stores/s/items/files/data.csv",
                            now);
            stores.insert(store);
            products.insert(
                    new Product(
                            "s",
                            "1",
                            Map.of("Iten Code", "1", "Price", "10", "Calories", "100"),
                            now));
            UserAccount admin =
                    new UserAccount(
                            "admin",
                            "admin@example.test",
                            "Admin",
                            "A",
                            "admin",
                            null,
                            null,
                            "",
                            false,
                            0,
                            0);
            String legacy = audit.startImport(admin, store, "previous.csv", "CSV upload", "live");
            flyway.migrate();
            assertEquals("Unknown", audits.find(legacy).orElseThrow().status());
            assertNull(audits.find(legacy).orElseThrow().catalogueStatus());
            assertEquals("10", products.findForStores(List.of("s")).getFirst().data().get("Price"));
            var config =
                    new VusionProperties(
                            "", "application/octet-stream", "api-eu.vusion.io", 3, false);
            String receipt = "{\"correlationId\":\"00000000-0000-4000-8000-000000000001\"}";
            var reply =
                    new AtomicReference<>(
                            new IntegrationResult("Accepted", 200, receipt, "Accepted", "live"));
            var result = new AtomicReference<ImportStatus>();
            var called = new AtomicInteger();
            var sentCsv = new AtomicReference<byte[]>();
            var entered = new CountDownLatch(1);
            var finish = new CountDownLatch(1);
            CsvGateway gateway =
                    (target, bytes) -> {
                        sentCsv.set(bytes);
                        if (called.incrementAndGet() == 1) {
                            entered.countDown();
                            try {
                                if (!finish.await(5, TimeUnit.SECONDS))
                                    throw new IllegalStateException("Test timed out");
                            } catch (InterruptedException ex) {
                                Thread.currentThread().interrupt();
                                throw new IllegalStateException(ex);
                            }
                        }
                        return reply.get();
                    };
            monitor =
                    new VusionStatusMonitor(
                            audits,
                            new VusionImportStatusService(config, json) {
                                @Override
                                public ImportStatus check(String endpoint, String body) {
                                    return result.get();
                                }
                            },
                            products,
                            tx);
            var service =
                    new ProductService(
                            access,
                            products,
                            new CsvParser(),
                            gateway,
                            audit,
                            audits,
                            tx,
                            config,
                            stores);
            byte[] csv = "Iten Code,Price,calories\n1,20,150\n".getBytes(StandardCharsets.UTF_8);
            try (var executor = Executors.newSingleThreadExecutor()) {
                var pending =
                        executor.submit(() -> service.importFile(admin, "s", "first.csv", csv));
                try {
                    assertTrue(entered.await(5, TimeUnit.SECONDS));
                    assertEquals(
                            "Validation failed",
                            service.importFile(admin, "s", "overlap.csv", csv).status());
                    assertEquals(1, called.get());
                    assertEquals(
                            "10",
                            products.findForStores(List.of("s")).getFirst().data().get("Price"));
                } finally {
                    finish.countDown();
                }
                var accepted = pending.get(5, TimeUnit.SECONDS);
                assertArrayEquals(csv, sentCsv.get());
                assertEquals("pending", audits.find(accepted.id()).orElseThrow().catalogueStatus());
                assertEquals(
                        "10", products.findForStores(List.of("s")).getFirst().data().get("Price"));
                result.set(status("FINISHED", 1, 0));
                monitor.check(accepted.id());
                assertEquals("applied", audits.find(accepted.id()).orElseThrow().catalogueStatus());
                assertEquals(
                        Map.of("Iten Code", "1", "Price", "20", "Calories", "150"),
                        products.findForStores(List.of("s")).getFirst().data());
                assertTrue(audits.pendingRows(accepted.id()).isEmpty());
                monitor.check(accepted.id()); // A repeated status lookup cannot reapply an earlier
                // upload.
            }
            var rejected =
                    service.importFile(
                            admin,
                            "s",
                            "rejected.csv",
                            "Iten Code,Price\n1,99\n".getBytes(StandardCharsets.UTF_8));
            result.set(status("FAILURE", 0, 1));
            monitor.check(rejected.id());
            assertEquals("unchanged", audits.find(rejected.id()).orElseThrow().catalogueStatus());
            assertEquals("20", products.findForStores(List.of("s")).getFirst().data().get("Price"));
            var partial =
                    service.importFile(
                            admin,
                            "s",
                            "partial.csv",
                            "Iten Code,Price\n1,99\n2,30\n".getBytes(StandardCharsets.UTF_8));
            result.set(status("FINISHED", 1, 1));
            monitor.check(partial.id());
            var partialEntry = audits.find(partial.id()).orElseThrow();
            assertEquals("review", partialEntry.catalogueStatus());
            assertTrue(audits.hasUnresolved("s"));
            assertEquals(1, products.findForStores(List.of("s")).size());
            assertThrows(
                    RuntimeException.class,
                    () -> monitor.reconcile(admin, partialEntry, true, "Partial import"));
            monitor.reconcile(admin, partialEntry, false, "Verified partial result in Manager");
            assertFalse(audits.hasUnresolved("s"));
            reply.set(new IntegrationResult("Unknown", null, "", "Timeout", "live"));
            var unknown = service.importFile(admin, "s", "unknown.csv", csv);
            var uncertain = audits.find(unknown.id()).orElseThrow();
            assertEquals("review", uncertain.catalogueStatus());
            monitor.reconcile(admin, uncertain, true, "Verified all submitted items in Manager");
            assertFalse(audits.hasUnresolved("s"));
            String interrupted =
                    tx.execute(
                            transaction -> {
                                products.lockStore("s");
                                String id =
                                        audit.startImport(
                                                admin,
                                                store,
                                                "interrupted.csv",
                                                "CSV upload",
                                                "live");
                                audits.stage(
                                        id,
                                        new CsvParser().parse(csv),
                                        OffsetDateTime.now().minusMinutes(1));
                                return id;
                            });
            monitor.checkPending();
            var stranded = audits.find(interrupted).orElseThrow();
            assertEquals("Unknown", stranded.status());
            assertEquals("review", stranded.catalogueStatus());
            assertTrue(audits.hasUnresolved("s"));
            monitor.reconcile(admin, stranded, false, "Confirmed file was never received");
            assertFalse(audits.hasUnresolved("s"));
            reply.set(new IntegrationResult("Accepted", 200, receipt, "Accepted", "live"));
            var created =
                    service.publishProduct(
                            admin,
                            "s",
                            null,
                            Map.of(
                                    "Item Code",
                                    "003",
                                    "Price",
                                    "25",
                                    "Dish Name",
                                    "Curry, rice",
                                    "Category",
                                    "Menu"));
            assertEquals("pending", audits.find(created.id()).orElseThrow().catalogueStatus());
            assertFalse(products.exists("s", "003"));
            result.set(status("FINISHED", 1, 0));
            monitor.check(created.id());
            assertTrue(products.exists("s", "003"));
            var edited =
                    service.publishProduct(
                            admin,
                            "s",
                            "003",
                            Map.of("Item Code", "", "Price", "30", "Calories", "999"));
            assertEquals("Accepted", edited.status());
            String header =
                    "Iten Code,Dish Name,Allergens,Price,Dairy,Gluten,Fish,Egg,Gluten Free,Halal,Spice Level";
            String expectedRow =
                    String.join(
                            ",",
                            List.of(
                                    "003",
                                    "\"Curry, rice\"",
                                    "",
                                    "30",
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    ""));
            assertEquals(
                    header + "\r\n" + expectedRow + "\r\n",
                    new String(sentCsv.get(), StandardCharsets.UTF_8));
            monitor.check(edited.id());
            monitor.check(
                    created.id()); // Rechecking an earlier import must not overwrite the newer
            // edit.
            assertEquals(
                    "30",
                    products.findForStores(List.of("s")).stream()
                            .filter(product -> product.code().equals("003"))
                            .findFirst()
                            .orElseThrow()
                            .data()
                            .get("Price"));
            assertEquals(
                    "Curry, rice", products.find("s", "003").orElseThrow().data().get("Dish Name"));
            assertFalse(products.find("s", "003").orElseThrow().data().containsKey("Category"));
            var existing =
                    service.publishProduct(
                            admin, "s", "1", Map.of("Price", "24", "Calories", "999"));
            assertEquals("Accepted", existing.status());
            monitor.check(existing.id());
            assertEquals("150", products.find("s", "1").orElseThrow().data().get("Calories"));
            assertEquals("24", products.find("s", "1").orElseThrow().data().get("Price"));
        } finally {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private ImportStatus status(String state, int valid, int invalid) {
        return new ImportStatus(
                "id",
                "SUCCESS",
                state,
                valid + invalid,
                valid,
                invalid,
                0,
                0,
                0,
                0,
                null,
                null,
                null,
                List.of());
    }
}
