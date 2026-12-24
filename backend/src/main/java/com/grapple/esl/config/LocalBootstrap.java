package com.grapple.esl.config;

import com.grapple.esl.audit.*;
import com.grapple.esl.auth.*;
import com.grapple.esl.company.*;
import com.grapple.esl.product.*;
import com.grapple.esl.store.*;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("local & !prod & !provision-admin")
public class LocalBootstrap implements ApplicationRunner {
    record LegacyData(
            List<Company> companies,
            List<Store> stores,
            List<UserAccount> users,
            List<Product> products,
            List<AuditEntry> logs) {}

    record Credential(String email, String name, String password) {}

    private final CompanyRepository companies;
    private final StoreRepository stores;
    private final UserRepository users;
    private final ProductRepository products;
    private final AuditRepository audits;
    private final CsvParser parser;
    private final PasswordEncoder passwords;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public LocalBootstrap(
            CompanyRepository companies,
            StoreRepository stores,
            UserRepository users,
            ProductRepository products,
            AuditRepository audits,
            CsvParser parser,
            PasswordEncoder passwords,
            ObjectMapper json,
            JdbcTemplate jdbc,
            TransactionTemplate transactions) {
        this.companies = companies;
        this.stores = stores;
        this.users = users;
        this.products = products;
        this.audits = audits;
        this.parser = parser;
        this.passwords = passwords;
        this.json = json;
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        Integer count =
                jdbc.queryForObject(
                        "SELECT count(*) FROM app_metadata WHERE id='local-bootstrap-v1'",
                        Integer.class);
        if (count != null && count > 0) return;
        Path local = Path.of(".local");
        Files.createDirectories(local);
        Path migrated = local.resolve("postgres-import.json");
        Path legacy = Files.exists(migrated) ? migrated : local.resolve("legacy-import.json");
        LegacyData imported =
                Files.exists(legacy) ? json.readValue(legacy.toFile(), LegacyData.class) : null;
        byte[] sample;
        try (var stream = new ClassPathResource("sample-menu.csv").getInputStream()) {
            sample = stream.readAllBytes();
        }
        List<UserAccount> seeds;
        if (imported != null && !imported.users().isEmpty()) seeds = imported.users();
        else seeds = generateAccounts(local.resolve("credentials.json"));
        transactions.executeWithoutResult(
                status -> {
                    String now = Instant.now().toString();
                    if (imported != null) {
                        imported.companies().forEach(companies::insert);
                        imported.stores().forEach(stores::insert);
                    } else {
                        companies.insert(new Company("grapple", "Demo Foods", now));
                        companies.insert(new Company("harbor", "Harbor Café", now));
                        stores.insert(
                                new Store(
                                        "demo-store-a",
                                        "grapple",
                                        "Demo Foods",
                                        "Demo Store A",
                                        null,
                                        now));
                        stores.insert(
                                new Store(
                                        "demo-store-b",
                                        "harbor",
                                        "Harbor Café",
                                        "Demo Store B",
                                        null,
                                        now));
                    }
                    seeds.forEach(users::insert);
                    if (imported != null) {
                        imported.products().forEach(products::insert);
                        imported.logs().forEach(audits::insert);
                    } else {
                        parser.parse(sample)
                                .forEach(
                                        row ->
                                                products.insert(
                                                        new Product(
                                                                "demo-store-a",
                                                                row.code(),
                                                                row.fields(),
                                                                now)));
                    }
                    jdbc.update("INSERT INTO app_metadata(id) VALUES('local-bootstrap-v1')");
                });
        System.out.println("GrappleESL local accounts and catalogue initialized.");
    }

    private List<UserAccount> generateAccounts(Path credentialsFile) throws IOException {
        List<Credential> credentials = new ArrayList<>();
        List<UserAccount> accounts = new ArrayList<>();
        add(
                accounts,
                credentials,
                "admin",
                "aisha@grappleesl.local",
                "Aisha Rahman",
                "AR",
                "admin",
                null,
                null);
        add(
                accounts,
                credentials,
                "grapple",
                "mohsin@grappleesl.local",
                "Mohsin Khan",
                "MK",
                "customer",
                "grapple",
                "demo-store-a");
        add(
                accounts,
                credentials,
                "harbor",
                "omar@grappleesl.local",
                "Omar Hassan",
                "OH",
                "customer",
                "harbor",
                "demo-store-b");
        Files.writeString(credentialsFile, json.writeValueAsString(credentials));
        try {
            Files.setPosixFilePermissions(
                    credentialsFile, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
        }
        return accounts;
    }

    private void add(
            List<UserAccount> users,
            List<Credential> credentials,
            String id,
            String email,
            String name,
            String initials,
            String role,
            String company,
            String store) {
        byte[] bytes = new byte[18];
        new SecureRandom().nextBytes(bytes);
        String password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        credentials.add(new Credential(email, name, password));
        users.add(
                new UserAccount(
                        id,
                        email,
                        name,
                        initials,
                        role,
                        company,
                        store,
                        passwords.encode(password),
                        false,
                        0,
                        0));
    }
}
