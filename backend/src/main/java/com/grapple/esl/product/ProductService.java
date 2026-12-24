package com.grapple.esl.product;

import com.grapple.esl.audit.AuditRepository;
import com.grapple.esl.audit.AuditService;
import com.grapple.esl.auth.*;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.*;
import com.grapple.esl.store.Store;
import com.grapple.esl.store.StoreRepository;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProductService {
    public record Submission(
            String id,
            String status,
            String message,
            Integer httpStatus,
            String responseBody,
            String mode) {}

    private final AccessService access;
    private final ProductRepository products;
    private final CsvParser parser;
    private final CsvGateway gateway;
    private final AuditService audit;
    private final AuditRepository audits;
    private final TransactionTemplate transactions;
    private final VusionProperties integration;
    private final StoreRepository stores;

    public ProductService(
            AccessService access,
            ProductRepository products,
            CsvParser parser,
            CsvGateway gateway,
            AuditService audit,
            AuditRepository audits,
            TransactionTemplate transactions,
            VusionProperties integration,
            StoreRepository stores) {
        this.access = access;
        this.products = products;
        this.parser = parser;
        this.gateway = gateway;
        this.audit = audit;
        this.audits = audits;
        this.transactions = transactions;
        this.integration = integration;
        this.stores = stores;
    }

    public Submission publishProduct(
            UserAccount user, String storeId, String existingCode, Map<String, String> fields) {
        access.requirePublisher(user);
        access.requireStore(user, storeId);
        if (fields == null || fields.isEmpty())
            throw ApiException.badRequest("Provide product fields.");
        Map<String, String> submitted = new LinkedHashMap<>();
        fields.forEach((name, value) -> submitted.put(name, value == null ? "" : value));
        String code =
                fields.entrySet().stream()
                        .filter(
                                entry ->
                                        CsvParser.CODE.equals(
                                                CsvParser.canonical(entry.getKey().trim())))
                        .map(entry -> entry.getValue() == null ? "" : entry.getValue().trim())
                        .findFirst()
                        .orElse("");
        if (existingCode != null) {
            if (!code.isEmpty() && !existingCode.equals(code))
                throw ApiException.badRequest("The item code cannot be changed.");
            if (code.isEmpty()) {
                String codeField =
                        submitted.keySet().stream()
                                .filter(
                                        name ->
                                                CsvParser.CODE.equals(
                                                        CsvParser.canonical(name.trim())))
                                .findFirst()
                                .orElse(CsvParser.CODE);
                submitted.put(codeField, existingCode);
            }
            code = existingCode;
        }
        return importFile(
                user,
                storeId,
                "product-" + code + ".csv",
                parser.encodeProduct(submitted),
                existingCode == null ? "create" : "edit");
    }

    private record Prepared(String id, Store store, int count, IntegrationResult failure) {}

    public Submission importFile(
            UserAccount user, String storeId, String filename, byte[] content, String source) {
        access.requirePublisher(user);
        access.requireStore(user, storeId);
        String action =
                "edit".equals(source)
                        ? "Product edit"
                        : "create".equals(source) ? "Product create" : "CSV upload";
        String safeName =
                filename == null
                        ? "products.csv"
                        : filename.substring(0, Math.min(255, filename.length()));
        Prepared prepared =
                transactions.execute(
                        status -> {
                            products.lockStore(storeId);
                            Store store = access.requireStore(user, storeId);
                            String id = audit.startImport(user, store, safeName, action, "live");
                            try {
                                access.requireActiveCompany(store);
                                if (audits.hasUnresolved(storeId))
                                    throw ApiException.badRequest(
                                            "This store has an unresolved submission. Check its activity log before publishing again.");
                                if (store.apiUrl() != null && !store.apiUrl().isBlank())
                                    stores.requireUniqueVendorStore(
                                            integration.vendorStoreId(store.apiUrl()), store.id());
                                List<CsvParser.Row> rows = parser.parse(content);
                                if ("create".equals(source) || "edit".equals(source)) {
                                    if (rows.size() != 1)
                                        throw ApiException.badRequest(
                                                "A product form must submit exactly one item.");
                                    boolean exists =
                                            products.exists(storeId, rows.getFirst().code());
                                    if ("create".equals(source) && exists)
                                        throw ApiException.badRequest(
                                                "This item code already exists. Edit the existing product.");
                                    if ("edit".equals(source) && !exists)
                                        throw ApiException.badRequest(
                                                "The product no longer exists.");
                                }
                                audits.stage(
                                        id,
                                        rows,
                                        OffsetDateTime.now(ZoneOffset.UTC)
                                                .plusSeconds(integration.timeoutSeconds() + 60L));
                                return new Prepared(id, store, rows.size(), null);
                            } catch (ApiException ex) {
                                IntegrationResult failure =
                                        new IntegrationResult(
                                                "Validation failed",
                                                null,
                                                "",
                                                ex.getMessage(),
                                                "live");
                                audits.finish(id, 0, failure);
                                return new Prepared(id, store, 0, failure);
                            }
                        });
        if (prepared.failure() != null) return result(prepared.id(), prepared.failure());

        if (!audits.canDispatch(prepared.id())) {
            audits.recoverInterrupted();
            return result(
                    prepared.id(),
                    new IntegrationResult(
                            "Unknown",
                            null,
                            "",
                            "The submission reservation expired. Verify the audit record before retrying.",
                            "live"));
        }
        IntegrationResult remote;
        try {
            remote = gateway.submit(prepared.store(), content);
        } catch (ApiException ex) {
            remote = new IntegrationResult("Failed", null, "", ex.getMessage(), "live");
        } catch (RuntimeException ex) {
            remote =
                    new IntegrationResult(
                            "Unknown",
                            null,
                            "",
                            "Submission could not be completed; check the audit record before retrying.",
                            "live");
        }
        IntegrationResult outcome = remote;
        try {
            transactions.executeWithoutResult(
                    status -> {
                        products.lockStore(storeId);
                        audits.finish(prepared.id(), prepared.count(), outcome);
                        if (outcome.accepted()) {
                            if (!"Processing"
                                    .equals(
                                            audits.find(prepared.id())
                                                    .orElseThrow()
                                                    .processingStatus())) {
                                audits.catalogueResult(
                                        prepared.id(),
                                        "review",
                                        "Vusion did not provide a usable processing reference. Verify this submission before publishing again.");
                            }
                        } else if ("Unknown".equals(outcome.status())) {
                            audits.catalogueResult(
                                    prepared.id(),
                                    "review",
                                    "The submission outcome is uncertain. Verify it in Vusion before publishing again.");
                        } else {
                            audits.catalogueResult(
                                    prepared.id(),
                                    "unchanged",
                                    "The submitted products were not accepted.");
                        }
                    });
        } catch (RuntimeException ex) {
            // The committed reservation remains recoverable if saving the receipt fails.
            return result(
                    prepared.id(),
                    new IntegrationResult(
                            "Unknown",
                            outcome.httpStatus(),
                            outcome.responseBody(),
                            "The receipt could not be saved. Check the audit record before retrying.",
                            "live"));
        }
        return result(prepared.id(), outcome);
    }

    private Submission result(String id, IntegrationResult result) {
        return new Submission(
                id,
                result.status(),
                result.message(),
                result.httpStatus(),
                result.responseBody(),
                result.mode());
    }
}
