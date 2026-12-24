package com.grapple.esl.auth;

import com.grapple.esl.audit.AuditRepository;
import com.grapple.esl.audit.AuditService;
import com.grapple.esl.product.*;
import java.nio.charset.StandardCharsets;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.*;
import com.grapple.esl.integration.VusionProperties;
import com.grapple.esl.store.*;
import jakarta.validation.Validation;
import java.util.UUID;
import java.time.Instant;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "GRAPPLE_ESL_TEST_DB_URL", matches = ".+")
class SecurityDatabaseTest {
    private CompanyRequest company(String name, String cr) {
        return new CompanyRequest(
                name,
                null,
                cr,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "Doha",
                "applicant@example.test",
                "+974 5555 1234");
    }

    @Test
    void rejectsDuplicateVendorOwnershipAndAllowsSafelyReleasedRegistration() throws Exception {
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
                .target("5")
                .load()
                .migrate();
        try (var validation = Validation.buildDefaultValidatorFactory()) {
            var companies = new CompanyRepository(jdbc);
            var stores = new StoreRepository(jdbc);
            var users = new UserRepository(jdbc);
            var access = new AccessService(users, stores, companies);
            var audits = new AuditRepository(jdbc, new ObjectMapper());
            var config =
                    new VusionProperties(
                            "", "application/octet-stream", "api-eu.vusion.io", 3, false);
            var profiles =
                    new CompanyService(
                            companies,
                            stores,
                            access,
                            config,
                            validation.getValidator(),
                            tx,
                            users,
                            audits);
            var registrations =
                    new RegistrationService(
                            companies,
                            profiles,
                            users,
                            new AccountFactory(NoOpPasswordEncoder.getInstance()),
                            access,
                            stores);
            var admin =
                    new UserAccount(
                            "admin",
                            "admin@example.test",
                            "Admin",
                            "A",
                            "admin",
                            null,
                            null,
                            "test",
                            false,
                            0,
                            0);
            users.insert(admin);
            CompanyRequest details = company("First Applicant", "CR123");
            // Existing rejected data must remain valid after the migration.
            jdbc.update(
                    "INSERT INTO companies(id,name,created,updated,commercial_registration_number,active,registration_status) VALUES('rejected','First Applicant','2026','2026','CR123',false,'rejected')");
            users.insert(
                    new UserAccount(
                            "old",
                            "applicant@example.test",
                            "Old Applicant",
                            "OA",
                            "company_admin",
                            "rejected",
                            null,
                            "old-password",
                            false,
                            0,
                            0));
            flyway.migrate();
            var old = users.findByEmail("applicant@example.test").orElseThrow();
            assertThrows(
                    ApiException.class, () -> registrations.review(old, "rejected", "released"));
            tx.executeWithoutResult(status -> registrations.review(admin, "rejected", "released"));
            assertTrue(users.findByEmail("applicant@example.test").isEmpty());
            assertTrue(users.find("old").orElseThrow().disabled());
            assertEquals("released", companies.find("rejected").orElseThrow().registrationStatus());
            tx.executeWithoutResult(
                    status ->
                            registrations.register(
                                    new RegistrationService.Request(
                                            details,
                                            "New Applicant",
                                            "applicant@example.test",
                                            "new-password")));
            var fresh = users.findByEmail("applicant@example.test").orElseThrow();
            assertNotEquals("old", fresh.id());
            assertEquals("new-password", fresh.passwordHash());
            assertFalse(companies.isActive(fresh.companyId()));
            tx.executeWithoutResult(
                    status -> registrations.review(admin, fresh.companyId(), "approved"));
            assertTrue(companies.isActive(fresh.companyId()));
            Instant expires = Instant.now().plusSeconds(120);
            var jwt =
                    Jwt.withTokenValue("test-token")
                            .header("alg", "HS256")
                            .subject(fresh.id())
                            .jti("session-test")
                            .expiresAt(expires)
                            .claim("role", "admin")
                            .build();
            assertThrows(InvalidBearerTokenException.class, () -> access.authenticate(jwt));
            users.createSession("session-test", fresh.id(), expires.getEpochSecond());
            var authenticated = access.authenticate(jwt);
            assertEquals("company_admin", authenticated.role());
            assertNull(authenticated.passwordHash());
            users.setDisabled(fresh.id(), true);
            assertThrows(InvalidBearerTokenException.class, () -> access.authenticate(jwt));
            users.setDisabled(fresh.id(), false);
            users.revoke("session-test", fresh.id());
            assertThrows(InvalidBearerTokenException.class, () -> access.authenticate(jwt));
            String first = profiles.create(admin, company("Second Company", "CR222")).id();
            String second = profiles.create(admin, company("Third Company", "CR333")).id();
            String base = "https://api-eu.vusion.io/vcloud/v1/stores/";
            var success = new AtomicInteger();
            var conflicts = new AtomicInteger();
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            try (var executor = Executors.newFixedThreadPool(2)) {
                var a =
                        executor.submit(
                                () ->
                                        attempt(
                                                profiles,
                                                tx,
                                                admin,
                                                first,
                                                "one",
                                                base + "SHARED/items/files/a.csv",
                                                ready,
                                                start,
                                                success,
                                                conflicts));
                var b =
                        executor.submit(
                                () ->
                                        attempt(
                                                profiles,
                                                tx,
                                                admin,
                                                second,
                                                "two",
                                                base + "shared/items/files/b.csv",
                                                ready,
                                                start,
                                                success,
                                                conflicts));
                try {
                    assertTrue(ready.await(5, TimeUnit.SECONDS));
                } finally {
                    start.countDown();
                }
                a.get(5, TimeUnit.SECONDS);
                b.get(5, TimeUnit.SECONDS);
            }
            assertEquals(1, success.get());
            assertEquals(1, conflicts.get());
            String occupied = stores.findAll().getFirst().id();
            var existing = stores.find(occupied).orElseThrow();
            String different = existing.companyId().equals(first) ? second : first;
            // A legacy conflicting mapping is retained but neither copy can publish until
            // corrected.
            stores.insert(
                    new Store(
                            "legacy",
                            different,
                            "Other",
                            "Legacy",
                            base + "shared/items/files/old.csv",
                            "2026"));
            var ex =
                    assertThrows(
                            ApiException.class,
                            () ->
                                    tx.executeWithoutResult(
                                            status ->
                                                    stores.requireUniqueVendorStore(
                                                            "shared", occupied)));
            assertEquals(409, ex.status().value());
            var gatewayCalls = new AtomicInteger();
            var publishing =
                    new ProductService(
                            access,
                            new ProductRepository(jdbc, new ObjectMapper()),
                            new CsvParser(),
                            (store, bytes) -> {
                                gatewayCalls.incrementAndGet();
                                throw new AssertionError(
                                        "Conflicting store must never contact Vusion");
                            },
                            new AuditService(audits, companies),
                            audits,
                            tx,
                            config,
                            stores);
            var blocked =
                    publishing.importFile(
                            admin,
                            occupied,
                            "duplicate.csv",
                            "Iten Code,Price\n1,2\n".getBytes(StandardCharsets.UTF_8),
                            "csv");
            assertEquals("Validation failed", blocked.status());
            assertEquals(0, gatewayCalls.get());
            assertEquals("unchanged", audits.find(blocked.id()).orElseThrow().catalogueStatus());
            tx.executeWithoutResult(
                    status ->
                            profiles.updateStore(
                                    admin,
                                    "legacy",
                                    "Legacy",
                                    base + "different/items/files/old.csv"));
            assertDoesNotThrow(
                    () ->
                            tx.executeWithoutResult(
                                    status -> stores.requireUniqueVendorStore("shared", occupied)));
        } finally {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private void attempt(
            CompanyService profiles,
            TransactionTemplate tx,
            UserAccount admin,
            String company,
            String id,
            String url,
            CountDownLatch ready,
            CountDownLatch start,
            AtomicInteger success,
            AtomicInteger conflicts) {
        ready.countDown();
        try {
            start.await();
            tx.executeWithoutResult(status -> profiles.createStore(admin, company, id, id, url));
            success.incrementAndGet();
        } catch (ApiException ex) {
            assertEquals(409, ex.status().value());
            conflicts.incrementAndGet();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
