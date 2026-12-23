package com.grapple.esl.audit;

import com.grapple.esl.auth.AccessService;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionImportStatusService;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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

    public AuditController(AccessService access, AuditRepository audits, VusionStatusMonitor statusMonitor) {
        this.access = access;
        this.audits = audits;
        this.statusMonitor = statusMonitor;
    }

    @GetMapping
    public List<AuditEntry> list(@AuthenticationPrincipal Jwt jwt) {
        return audits.findFor(access.user(jwt));
    }

    public record ReconciliationRequest(@NotNull Boolean confirmed,@NotBlank @Size(max=500) String note) {}

    @PostMapping("/{id}/reconcile")
    public ResponseEntity<Void> reconcile(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody ReconciliationRequest request) {
        var user=access.user(jwt);
        var entry=audits.findFor(user).stream().filter(log->log.id().equals(id)).findFirst()
            .orElseThrow(()->ApiException.notFound("Audit record not found."));
        access.requireCompanyManager(user,entry.companyId());
        access.requireStore(user,entry.store());
        statusMonitor.reconcile(user,entry,request.confirmed(),request.note());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/vusion-status")
    public VusionImportStatusService.ImportStatus checkStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        var user = access.user(jwt);
        var log = audits.findFor(user).stream().filter(entry -> entry.id().equals(id)).findFirst()
            .orElseThrow(() -> ApiException.notFound("Audit record not found."));
        if (!"live".equals(log.mode()) || log.store() == null || log.responseBody() == null) {
            throw ApiException.badRequest("This action has no live Vusion import to check.");
        }
        access.requireStore(user, log.store());
        return statusMonitor.check(id);
    }
}
