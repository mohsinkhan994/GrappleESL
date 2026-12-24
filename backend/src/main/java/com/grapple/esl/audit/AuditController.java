package com.grapple.esl.audit;

import com.grapple.esl.auth.AccessService;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.common.PageResult;
import com.grapple.esl.auth.UserAccount;
import org.springframework.web.bind.annotation.RequestParam;
import com.grapple.esl.integration.VusionImportStatusService;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final AccessService access;
    private final AuditRepository audits;
    private final VusionStatusMonitor statusMonitor;

    public AuditController(
            AccessService access, AuditRepository audits, VusionStatusMonitor statusMonitor) {
        this.access = access;
        this.audits = audits;
        this.statusMonitor = statusMonitor;
    }

    private UserAccount scopedUser(UserAccount user, String store) {
        if (!"all".equals(store)) access.requireStore(user, store);
        return user;
    }

    @GetMapping
    public List<AuditEntry> list(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "all") String store,
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "") String search) {
        return audits.findFor(scopedUser(user, store), store, status, search);
    }

    @GetMapping("/page")
    public PageResult<AuditEntry> page(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "all") String store,
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return audits.page(scopedUser(user, store), store, status, search, page, size);
    }

    @GetMapping("/monitor")
    public AuditRepository.Monitor monitor(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(required = false) String noticeId,
            @RequestParam(required = false) String detailId) {
        return audits.monitor(user, noticeId, detailId);
    }

    @GetMapping("/{id}")
    public AuditEntry detail(@AuthenticationPrincipal UserAccount user, @PathVariable String id) {
        return audits.findFor(user, id)
                .orElseThrow(() -> ApiException.notFound("Audit record not found."));
    }

    public record ReconciliationRequest(
            @NotNull Boolean confirmed, @NotBlank @Size(max = 500) String note) {}

    @PostMapping("/{id}/reconcile")
    public ResponseEntity<Void> reconcile(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @Valid @RequestBody ReconciliationRequest request) {
        var entry =
                audits.findFor(user, id)
                        .orElseThrow(() -> ApiException.notFound("Audit record not found."));
        access.requireCompanyManager(user, entry.companyId());
        access.requireStore(user, entry.store());
        statusMonitor.reconcile(user, entry, request.confirmed(), request.note());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/vusion-status")
    public VusionImportStatusService.ImportStatus checkStatus(
            @AuthenticationPrincipal UserAccount user, @PathVariable String id) {
        var log =
                audits.findFor(user, id)
                        .orElseThrow(() -> ApiException.notFound("Audit record not found."));
        if (!"live".equals(log.mode()) || log.store() == null || log.responseBody() == null) {
            throw ApiException.badRequest("This action has no live Vusion import to check.");
        }
        access.requireStore(user, log.store());
        return statusMonitor.check(id);
    }
}
