package com.grapple.esl.audit;

import com.grapple.esl.auth.AccessService;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionImportStatusService;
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
    private final VusionImportStatusService statusService;

    public AuditController(AccessService access, AuditRepository audits, VusionImportStatusService statusService) {
        this.access = access;
        this.audits = audits;
        this.statusService = statusService;
    }

    @GetMapping("/{id}/vusion-status")
    public VusionImportStatusService.ImportStatus checkStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        var user = access.user(jwt);
        var log = audits.findFor(user).stream().filter(entry -> entry.id().equals(id)).findFirst()
            .orElseThrow(() -> ApiException.notFound("Audit record not found."));
        if (!"live".equals(log.mode()) || log.store() == null || log.responseBody() == null) {
            throw ApiException.badRequest("This action has no live Vusion import to check.");
        }
        return statusService.check(access.requireStore(user, log.store()), log.responseBody());
    }
}
