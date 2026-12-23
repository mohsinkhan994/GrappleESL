package com.grapple.esl.audit;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionImportStatusService;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class VusionStatusMonitor {
    private static final int MAX_ATTEMPTS = 20;
    private static final List<String> TERMINAL = List.of("Success", "Failure", "Partial success");
    private static final Logger log = LoggerFactory.getLogger(VusionStatusMonitor.class);
    private final AuditRepository audits;
    private final VusionImportStatusService vusion;

    public VusionStatusMonitor(AuditRepository audits, VusionImportStatusService vusion) {
        this.audits = audits;
        this.vusion = vusion;
    }

    @Scheduled(fixedDelayString="${grapple.integration.status-poll-ms:5000}")
    public void checkPending() {
        for (var target : audits.dueForProcessing()) {
            try {
                check(target, false);
            } catch (ApiException ex) {
                log.debug("Vusion event lookup will be retried if due for audit {}: {}", target.id(), ex.getMessage());
            } catch (RuntimeException ex) {
                log.warn("Unable to persist Vusion event lookup for audit {}", target.id());
            }
        }
    }

    public ImportStatus check(String id) {
        return check(audits.statusTarget(id).orElseThrow(() -> ApiException.badRequest("This action has no confirmed Vusion upload.")), true);
    }

    private ImportStatus check(AuditRepository.StatusTarget target, boolean manual) {
        OffsetDateTime checkedAt = OffsetDateTime.now(ZoneOffset.UTC);
        int attempts = manual && target.attempts() >= MAX_ATTEMPTS ? 1 : target.attempts() + 1;
        ImportStatus result;
        try {
            result = vusion.check(target.apiUrl(), target.responseBody());
        } catch (ApiException ex) {
            boolean verified = target.processingStatus() != null && TERMINAL.contains(target.processingStatus());
            OffsetDateTime next = verified ? null : nextCheck(attempts);
            String state = verified ? target.processingStatus() : next == null ? "Status unavailable" : "Processing";
            audits.saveProcessingError(target,state,ex.getMessage(),attempts,checkedAt,next);
            throw ex;
        }
        OffsetDateTime next = result.complete() ? null : nextCheck(attempts);
        String state = result.complete() ? result.outcome() : next == null ? "Status unavailable" : "Processing";
        audits.saveProcessing(target,result,state,attempts,checkedAt,next);
        return result;
    }

    private OffsetDateTime nextCheck(int attempts) {
        return attempts >= MAX_ATTEMPTS ? null : OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(Math.min(60, attempts * 3L));
    }
}
