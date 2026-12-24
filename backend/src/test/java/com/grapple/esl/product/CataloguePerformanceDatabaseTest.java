package com.grapple.esl.product;

import com.grapple.esl.audit.*;
import com.grapple.esl.auth.*;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.*;
import com.grapple.esl.integration.*;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import com.grapple.esl.store.*;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "GRAPPLE_ESL_TEST_DB_URL", matches = ".+")
class CataloguePerformanceDatabaseTest {
    @Test
    void boundedQueriesAndBatchMergesKeepCompleteScopedData() {
        String schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("GRAPPLE_ESL_TEST_DB_URL");
        var ds =
                new DriverManagerDataSource(
                        url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema,
                        System.getenv("GRAPPLE_ESL_TEST_DB_USER"),
                        System.getenv("GRAPPLE_ESL_TEST_DB_PASSWORD"));
        var jdbc = new JdbcTemplate(ds);
        var tx = new TransactionTemplate(new JdbcTransactionManager(ds));
        var flyway = Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).load();
        Flyway.configure()
                .dataSource(ds)
                .schemas(schema)
                .defaultSchema(schema)
                .target("6")
                .load()
                .migrate();
        try {
            var json = new ObjectMapper();
            var companies = new CompanyRepository(jdbc);
            var stores = new StoreRepository(jdbc);
            var products = new ProductRepository(jdbc, json);
            var audits = new AuditRepository(jdbc, json);
            var users = new UserRepository(jdbc);
            var access = new AccessService(users, stores, companies);
            String now = Instant.now().toString();
            companies.insert(new Company("a", "Company A", now));
            companies.insert(new Company("b", "Company B", now));
            stores.insert(new Store("one", "a", "Company A", "One", null, now));
            stores.insert(new Store("two", "a", "Company A", "Two", null, now));
            stores.insert(new Store("private", "b", "Company B", "Private", null, now));
            products.insert(
                    new Product(
                            "one",
                            "item2",
                            Map.of(
                                    "Iten Code",
                                    "item2",
                                    "Price",
                                    "2",
                                    "Calories",
                                    "100",
                                    "Description",
                                    "Preserved",
                                    "Énergie",
                                    "ÉCLAIR"),
                            now));
            products.insert(
                    new Product(
                            "one",
                            "item10",
                            Map.of(
                                    "Iten Code",
                                    "item10",
                                    "Price",
                                    "10",
                                    "calories",
                                    "200",
                                    "New Field",
                                    "Visible across pages",
                                    "énergie",
                                    "Crème"),
                            now));
            products.insert(
                    new Product("two", "item3", Map.of("Iten Code", "item3", "Price", "3"), now));
            products.insert(
                    new Product(
                            "private",
                            "secret",
                            Map.of("Iten Code", "secret", "Hidden", "secret"),
                            now));
            flyway.migrate(); // Existing catalogue survives the new collation and indexes.
            assertEquals(4, products.countForStores(List.of("one", "two", "private")));
            var viewer =
                    new UserAccount(
                            "v",
                            "v@example.test",
                            "Viewer",
                            "V",
                            "viewer",
                            "a",
                            "one",
                            "",
                            false,
                            0,
                            0);
            var companyAdmin =
                    new UserAccount(
                            "c",
                            "c@example.test",
                            "Admin",
                            "A",
                            "company_admin",
                            "a",
                            null,
                            "",
                            false,
                            0,
                            0);
            List<String> visible = access.stores(viewer).stream().map(Store::id).toList();
            assertEquals(List.of("one"), visible);
            assertEquals(2, access.stores(companyAdmin).size());
            var first = products.pageForStores(visible, "", "Iten Code", false, true, 0, 1);
            var second = products.pageForStores(visible, "", "Iten Code", false, true, 1, 1);
            assertEquals(2, first.total());
            assertEquals("item2", first.items().getFirst().code());
            assertEquals("item10", second.items().getFirst().code());
            assertEquals(
                    "item10",
                    products.pageForStores(visible, "", "Price", false, false, 0, 1)
                            .items()
                            .getFirst()
                            .code());
            assertEquals(
                    1,
                    products.pageForStores(
                                    visible, "visible across pages", null, false, true, 0, 50)
                            .total());
            assertEquals(
                    0, products.pageForStores(visible, "secret", null, false, true, 0, 50).total());
            assertTrue(products.columnsForStores(visible).contains("New Field"));
            assertFalse(products.columnsForStores(visible).contains("Hidden"));
            assertEquals(
                    1,
                    products.columnsForStores(visible).stream()
                            .filter(name -> name.equalsIgnoreCase("calories"))
                            .count());
            assertEquals(
                    1,
                    products.columnsForStores(visible).stream()
                            .filter(name -> name.equalsIgnoreCase("énergie"))
                            .count());
            assertEquals(
                    1, products.pageForStores(visible, "éclair", null, false, true, 0, 50).total());
            assertThrows(
                    ApiException.class,
                    () -> products.pageForStores(visible, "", null, false, true, 0, 201));
            assertEquals(2, products.findForStores(visible).size());
            // Bulk apply keeps fields absent from the CSV and established column spelling.
            List<CsvParser.Row> rows =
                    new ArrayList<>(
                            IntStream.rangeClosed(1, 9999)
                                    .mapToObj(
                                            i ->
                                                    new CsvParser.Row(
                                                            "bulk" + i,
                                                            Map.of(
                                                                    "Iten Code",
                                                                    "bulk" + i,
                                                                    "Price",
                                                                    "5")))
                                    .toList());
            rows.add(
                    new CsvParser.Row(
                            "item2",
                            Map.of("Item Code", "item2", "calories", "150", "Price", "12")));
            tx.executeWithoutResult(
                    status -> {
                        products.lockStore("one");
                        products.mergeAll("one", rows);
                    });
            assertEquals(10001, products.countForStores(visible));
            var merged =
                    products.pageForStores(visible, "Preserved", null, false, true, 0, 50)
                            .items()
                            .getFirst();
            assertEquals("150", merged.data().get("Calories"));
            assertEquals("Preserved", merged.data().get("Description"));
            assertEquals(
                    50,
                    products.pageForStores(visible, "", null, false, true, 0, 50).items().size());
            assertEquals(10001, products.findForStores(visible).size());
            // Dashboard and logs still reflect every scoped submission, not the current page.
            audits.insert(
                    new AuditEntry(
                            "success",
                            "a",
                            "one",
                            "Company A",
                            "Alice",
                            "alice@example.test",
                            "success.csv",
                            1,
                            "Accepted",
                            now,
                            "ok",
                            "CSV upload",
                            200,
                            "{}",
                            "live"));
            audits.insert(
                    new AuditEntry(
                            "failure",
                            "a",
                            "one",
                            "Company A",
                            "Bob",
                            "bob@example.test",
                            "failure.csv",
                            1,
                            "Accepted",
                            now,
                            "receipt",
                            "CSV upload",
                            200,
                            "{}",
                            "live"));
            audits.insert(
                    new AuditEntry(
                            "pending",
                            "a",
                            "one",
                            "Company A",
                            "Alice",
                            "alice@example.test",
                            "pending.csv",
                            1,
                            "Pending",
                            now,
                            "waiting",
                            "CSV upload",
                            null,
                            null,
                            "live"));
            audits.insert(
                    new AuditEntry(
                            "two-store",
                            "a",
                            "two",
                            "Company A",
                            "Alice",
                            "alice@example.test",
                            "other.csv",
                            1,
                            "Failed",
                            now,
                            "failed",
                            "CSV upload",
                            400,
                            "{}",
                            "live"));
            audits.insert(
                    new AuditEntry(
                            "private-log",
                            "b",
                            "private",
                            "Company B",
                            "Private",
                            "p@example.test",
                            "secret.csv",
                            1,
                            "Failed",
                            now,
                            "secret",
                            "CSV upload",
                            400,
                            "{}",
                            "live"));
            jdbc.update(
                    "UPDATE audit_logs SET processing_status='Success',catalogue_status='applied' WHERE id='success'");
            var failure =
                    new ImportStatus(
                            "id",
                            "SUCCESS",
                            "FAILURE",
                            1,
                            0,
                            1,
                            0,
                            0,
                            0,
                            0,
                            null,
                            null,
                            null,
                            List.of(new VusionImportStatusService.Rejection(7, "Invalid calorie")));
            jdbc.update(
                    "UPDATE audit_logs SET processing_status='Failure',processing_result=? WHERE id='failure'",
                    json.writeValueAsString(failure));
            jdbc.update("UPDATE audit_logs SET catalogue_status='pending' WHERE id='pending'");
            assertEquals(3, audits.page(viewer, "all", "all", "", 0, 1).total());
            assertEquals(
                    1,
                    audits.page(viewer, "all", "Failure", "Line 7: Invalid calorie", 0, 50)
                            .items()
                            .size());
            assertEquals(0, audits.page(viewer, "all", "all", "secret", 0, 50).total());
            assertEquals(4, audits.page(companyAdmin, "all", "all", "", 0, 50).total());
            assertEquals(1, audits.findFor(viewer, "all", "Failure", "Bob").size());
            assertTrue(audits.findFor(viewer, "private-log").isEmpty());
            var monitor = audits.monitor(viewer, "success", "private-log");
            assertEquals(1, monitor.catalogueRevision());
            assertEquals("pending", monitor.open().getFirst().id());
            assertEquals("success", monitor.notice().id());
            assertNull(monitor.detail());
            var overview = audits.overview(viewer, ZoneId.of("Asia/Qatar"));
            assertEquals(new AuditRepository.Totals(3, 1, 1, 1), overview.totals());
            assertEquals(
                    3, overview.days().stream().mapToLong(AuditRepository.DayCount::count).sum());
            assertEquals(3, overview.recent().size());
        } finally {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }
}
