package com.grapple.esl.audit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.grapple.esl.audit.AuditRepository.StatusTarget;
import com.grapple.esl.integration.VusionImportStatusService;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import com.grapple.esl.product.ProductRepository;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class VusionStatusConcurrencyTest {
    private final AuditRepository audits = mock(AuditRepository.class);
    private final VusionImportStatusService vusion = mock(VusionImportStatusService.class);
    private final ImportStatus finished =
            new ImportStatus(
                    "id", "SUCCESS", "FINISHED", 2, 2, 0, 0, 0, 0, 0, null, null, null, List.of());

    private StatusTarget target(String id, String store) {
        return new StatusTarget(id, store, "endpoint-" + store, "receipt-" + id, "Processing", 0);
    }

    private VusionStatusMonitor monitor() {
        return new VusionStatusMonitor(
                audits, vusion, mock(ProductRepository.class), mock(TransactionTemplate.class));
    }

    @Test
    void checksDifferentStoresTogetherWithAtMostFourActiveWorkers() throws Exception {
        var due = new ArrayList<StatusTarget>();
        for (int i = 1; i <= 6; i++) {
            var target = target("upload-" + i, "store-" + i);
            due.add(target);
            when(audits.dueStatusTarget(target.id())).thenReturn(Optional.of(target));
        }
        var sameStore = target("older-upload", "store-1");
        due.add(sameStore);
        due.add(target("already-checked", "store-7"));
        when(audits.dueForProcessing()).thenReturn(due);

        var firstFour = new CountDownLatch(4);
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        when(vusion.check(anyString(), anyString()))
                .thenAnswer(
                        invocation -> {
                            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
                            firstFour.countDown();
                            try {
                                assertTrue(release.await(5, TimeUnit.SECONDS));
                                return finished;
                            } finally {
                                active.decrementAndGet();
                            }
                        });

        try (var monitor = monitor();
                var scheduler = Executors.newSingleThreadExecutor()) {
            var batch = scheduler.submit(monitor::checkPending);
            try {
                assertTrue(
                        firstFour.await(5, TimeUnit.SECONDS),
                        "Four stores should be checked together");
                assertEquals(4, active.get());
            } finally {
                release.countDown();
            }
            batch.get(5, TimeUnit.SECONDS);
        }
        assertEquals(4, peak.get());
        verify(vusion, times(6)).check(anyString(), anyString());
        verify(audits, never()).dueStatusTarget(sameStore.id());
        verify(audits).dueStatusTarget("already-checked");
    }

    @Test
    void manualCheckSharesTheScheduledLookupForTheSameSubmission() throws Exception {
        var target = target("upload", "store");
        when(audits.dueForProcessing()).thenReturn(List.of(target));
        when(audits.dueStatusTarget(target.id())).thenReturn(Optional.of(target));
        when(audits.statusTarget(target.id())).thenReturn(Optional.of(target));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(vusion.check(target.apiUrl(), target.responseBody()))
                .thenAnswer(
                        invocation -> {
                            entered.countDown();
                            assertTrue(release.await(5, TimeUnit.SECONDS));
                            return finished;
                        });

        try (var monitor = monitor();
                var scheduler = Executors.newSingleThreadExecutor()) {
            var batch = scheduler.submit(monitor::checkPending);
            var manual = new FutureTask<>(() -> monitor.check(target.id()));
            Thread caller = Thread.ofPlatform().unstarted(manual);
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                caller.start();
                assertTimeoutPreemptively(
                        Duration.ofSeconds(2),
                        () -> {
                            while (caller.getState() != Thread.State.WAITING) {
                                Thread.sleep(5);
                            }
                        });
            } finally {
                release.countDown();
            }
            assertSame(finished, manual.get(5, TimeUnit.SECONDS));
            batch.get(5, TimeUnit.SECONDS);
        }
        verify(vusion).check(target.apiUrl(), target.responseBody());
        verify(audits, never()).statusTarget(target.id());
    }
}
