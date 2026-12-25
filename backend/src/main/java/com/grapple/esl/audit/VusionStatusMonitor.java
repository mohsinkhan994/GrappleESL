package com.grapple.esl.audit;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionImportStatusService;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import com.grapple.esl.product.ProductRepository;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class VusionStatusMonitor implements AutoCloseable {
    private static final int CHECK_WORKERS = 4;
    private static final int CHECK_QUEUE_CAPACITY = 16;
    private static final int MAX_ATTEMPTS = 20;
    private static final List<String> TERMINAL = List.of("Success", "Failure", "Partial success");
    private static final Logger log = LoggerFactory.getLogger(VusionStatusMonitor.class);
    private final ThreadPoolExecutor workers =
            new ThreadPoolExecutor(
                    CHECK_WORKERS,
                    CHECK_WORKERS,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(CHECK_QUEUE_CAPACITY),
                    Thread.ofPlatform().name("vusion-status-", 1).factory());
    private final ConcurrentMap<String, CompletableFuture<ImportStatus>> inFlight =
            new ConcurrentHashMap<>();
    private final AuditRepository audits;
    private final VusionImportStatusService vusion;
    private final ProductRepository products;
    private final TransactionTemplate transactions;

    public VusionStatusMonitor(
            AuditRepository audits,
            VusionImportStatusService vusion,
            ProductRepository products,
            TransactionTemplate transactions) {
        this.audits = audits;
        this.vusion = vusion;
        this.products = products;
        this.transactions = transactions;
    }

    @Scheduled(fixedDelayString = "${grapple.integration.status-poll-ms:5000}")
    public void checkPending() {
        audits.recoverInterrupted();
        var checkedStores = new HashSet<String>();
        var checks = new ArrayList<CompletableFuture<ImportStatus>>();
        for (var target : audits.dueForProcessing()) {
            if (target.storeId() != null && !checkedStores.add(target.storeId())) continue;

            checks.add(
                    enqueue(target.id(), () -> checkIfDue(target.id()))
                            .exceptionally(
                                    failure -> {
                                        Throwable cause =
                                                failure instanceof CompletionException
                                                        ? failure.getCause()
                                                        : failure;
                                        if (cause instanceof ApiException ex) {
                                            log.debug(
                                                    "Vusion event lookup will be retried if due for audit {}: {}",
                                                    target.id(),
                                                    ex.getMessage());
                                        } else {
                                            log.warn(
                                                    "Unable to persist Vusion event lookup for audit {}",
                                                    target.id(),
                                                    cause);
                                        }
                                        return null;
                                    }));
        }

        // Wait for this batch so the fixed-delay scheduler cannot stack another one behind it.
        CompletableFuture.allOf(checks.toArray(CompletableFuture[]::new)).join();
    }

    private ImportStatus checkIfDue(String id) {
        // A manual check may have finished while this request was waiting for a worker.
        return audits.dueStatusTarget(id).map(target -> check(target, false)).orElse(null);
    }

    public ImportStatus check(String id) {
        ImportStatus result;
        do {
            try {
                result =
                        enqueue(
                                        id,
                                        () -> {
                                            var target =
                                                    audits.statusTarget(id)
                                                            .orElseThrow(
                                                                    () ->
                                                                            ApiException.badRequest(
                                                                                    "This action has no confirmed Vusion upload."));
                                            return check(target, true);
                                        })
                                .join();
            } catch (CompletionException ex) {
                if (ex.getCause() instanceof RuntimeException cause) throw cause;
                throw ex;
            }
            // An automatic check can skip an event that was rescheduled while queued.
        } while (result == null);
        return result;
    }

    private CompletableFuture<ImportStatus> enqueue(String id, Supplier<ImportStatus> check) {
        var result = new CompletableFuture<ImportStatus>();
        var existing = inFlight.putIfAbsent(id, result);
        if (existing != null) return existing;

        try {
            workers.execute(
                    () -> {
                        ImportStatus status;
                        try {
                            status = check.get();
                        } catch (RuntimeException | Error failure) {
                            inFlight.remove(id, result);
                            result.completeExceptionally(failure);
                            return;
                        }
                        inFlight.remove(id, result);
                        result.complete(status);
                    });
        } catch (RejectedExecutionException ex) {
            inFlight.remove(id, result);
            result.completeExceptionally(
                    new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "Vusion status checks are busy. Try again shortly."));
        }
        return result;
    }

    @Override
    @PreDestroy
    public void close() {
        workers.close();
    }

    private ImportStatus check(AuditRepository.StatusTarget target, boolean manual) {
        OffsetDateTime checkedAt = OffsetDateTime.now(ZoneOffset.UTC);
        int attempts = manual && target.attempts() >= MAX_ATTEMPTS ? 1 : target.attempts() + 1;
        ImportStatus result;
        try {
            result = vusion.check(target.apiUrl(), target.responseBody());
        } catch (ApiException ex) {
            boolean verified =
                    target.processingStatus() != null
                            && TERMINAL.contains(target.processingStatus());
            OffsetDateTime next = verified ? null : nextCheck(attempts);
            String state =
                    verified
                            ? target.processingStatus()
                            : next == null ? "Status unavailable" : "Processing";
            transactions.executeWithoutResult(
                    transaction -> {
                        lockStore(target.storeId());
                        if (audits.saveProcessingError(
                                        target, state, ex.getMessage(), attempts, checkedAt, next)
                                && !verified) {
                            if (next == null)
                                audits.catalogueResult(
                                        target.id(),
                                        "review",
                                        "Vusion status could not be verified. Reconcile this submission before publishing again.");
                            else audits.catalogueResult(target.id(), "pending", null);
                        }
                    });
            throw ex;
        }
        OffsetDateTime next = result.complete() ? null : nextCheck(attempts);
        String state =
                result.complete()
                        ? result.outcome()
                        : next == null ? "Status unavailable" : "Processing";
        try {
            transactions.executeWithoutResult(
                    transaction -> {
                        lockStore(target.storeId());
                        if (!audits.saveProcessing(
                                target, result, state, attempts, checkedAt, next)) return;
                        AuditEntry entry = audits.find(target.id()).orElseThrow();
                        if (!unresolved(entry)) return;
                        if (result.complete()) {
                            String catalogueState = catalogueState(result, entry.count());
                            if ("applied".equals(catalogueState)) {
                                applyRows(entry);
                                audits.catalogueResult(
                                        entry.id(),
                                        "applied",
                                        "All submitted product rows were verified by Vusion.");
                            } else if ("unchanged".equals(catalogueState)) {
                                audits.catalogueResult(
                                        entry.id(),
                                        "unchanged",
                                        "Vusion rejected the import without reporting valid product rows.");
                            } else {
                                audits.catalogueResult(
                                        entry.id(),
                                        "review",
                                        "Vusion did not confirm every submitted row. Catalogue unchanged until an administrator reconciles the import.");
                            }
                        } else if (next == null) {
                            audits.catalogueResult(
                                    entry.id(),
                                    "review",
                                    "Vusion status checks were exhausted. Reconcile this submission before publishing again.");
                        } else {
                            audits.catalogueResult(entry.id(), "pending", null);
                        }
                    });
        } catch (RuntimeException ex) {
            if (!result.complete()) throw ex;
            // A failed catalogue transaction rolled back; preserve the verified receipt for
            // recovery.
            transactions.executeWithoutResult(
                    transaction -> {
                        lockStore(target.storeId());
                        if (audits.saveProcessing(
                                target, result, state, attempts, checkedAt, null)) {
                            audits.catalogueResult(
                                    target.id(),
                                    "review",
                                    "Vusion reported a result but local catalogue persistence failed. Reconcile this submission.");
                        }
                    });
            log.warn("Unable to apply verified Vusion result for audit {}", target.id());
        }
        return result;
    }

    static String catalogueState(ImportStatus result, int submittedCount) {
        boolean noDeletes = result.deleted() == null || result.deleted() == 0;
        if ("Success".equals(result.outcome())
                && java.util.Objects.equals(result.valid(), submittedCount)
                && (result.records() == null || result.records() == submittedCount)
                && (result.ignored() == null || result.ignored() == 0)
                && noDeletes) return "applied";
        if ("Failure".equals(result.outcome())
                && java.util.Objects.equals(result.valid(), 0)
                && (result.created() == null || result.created() == 0)
                && (result.modified() == null || result.modified() == 0)
                && noDeletes) return "unchanged";
        // shortcut: vendor row-number and deletion semantics are unverified; reconcile partial or
        // ambiguous imports manually.
        return "review";
    }

    private boolean unresolved(AuditEntry entry) {
        return "pending".equals(entry.catalogueStatus())
                || "review".equals(entry.catalogueStatus());
    }

    private void lockStore(String storeId) {
        if (storeId != null) products.lockStore(storeId);
    }

    private void applyRows(AuditEntry entry) {
        var rows = audits.pendingRows(entry.id());
        if (rows.isEmpty() || rows.size() != entry.count())
            throw ApiException.badRequest(
                    "Saved product rows are incomplete. Reconcile this submission manually.");
        products.mergeAll(entry.store(), rows);
    }

    public void reconcile(UserAccount actor, AuditEntry logEntry, boolean confirmed, String note) {
        transactions.executeWithoutResult(
                transaction -> {
                    lockStore(logEntry.store());
                    AuditEntry entry = audits.find(logEntry.id()).orElseThrow();
                    if (!"review".equals(entry.catalogueStatus()))
                        throw ApiException.badRequest(
                                "This submission is no longer awaiting reconciliation.");
                    if (confirmed) {
                        if ("Partial success".equals(entry.processingStatus())
                                || "Failure".equals(entry.processingStatus())) {
                            throw ApiException.badRequest(
                                    "Vusion reported rejected rows. Review the affected products before releasing this submission.");
                        }
                        applyRows(entry);
                    }
                    String explanation =
                            (confirmed
                                            ? "All submitted rows manually verified and applied. "
                                            : "Released with catalogue unchanged. ")
                                    + actor.email()
                                    + " · "
                                    + Instant.now()
                                    + " · "
                                    + note.strip();
                    audits.catalogueResult(
                            entry.id(), confirmed ? "applied" : "released", explanation);
                });
    }

    private OffsetDateTime nextCheck(int attempts) {
        return attempts >= MAX_ATTEMPTS
                ? null
                : OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(Math.min(60, attempts * 3L));
    }
}
