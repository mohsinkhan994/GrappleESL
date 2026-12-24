package com.grapple.esl.common;

import com.grapple.esl.audit.*;
import com.grapple.esl.auth.*;
import com.grapple.esl.company.*;
import com.grapple.esl.product.*;
import com.grapple.esl.store.Store;
import java.util.List;
import java.time.ZoneId;
import java.time.DateTimeException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceController {
    public record Persona(
            String id,
            String name,
            String email,
            String customer,
            String store,
            String role,
            String initials) {}

    public record Workspace(
            Persona persona,
            List<Company> companies,
            List<Store> stores,
            List<Product> products,
            List<AuditEntry> logs,
            String mode) {}

    private final AccessService access;
    private final CompanyRepository companies;
    private final ProductRepository products;
    private final AuditRepository audits;

    public WorkspaceController(
            AccessService access,
            CompanyRepository companies,
            ProductRepository products,
            AuditRepository audits) {
        this.access = access;
        this.companies = companies;
        this.products = products;
        this.audits = audits;
    }

    @GetMapping
    public Workspace get(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "false") boolean compact) {
        List<Store> stores = access.stores(user);
        List<Company> visible =
                user.admin()
                        ? companies.findAll()
                        : companies.find(user.companyId()).stream().toList();
        Persona persona =
                new Persona(
                        user.id(),
                        user.name(),
                        user.email(),
                        user.admin() ? "GrappleESL" : visible.getFirst().name(),
                        user.storeId() == null
                                ? (stores.isEmpty() ? "" : stores.getFirst().id())
                                : user.storeId(),
                        user.role(),
                        user.initials());
        return new Workspace(
                persona,
                visible,
                stores,
                compact
                        ? List.of()
                        : products.findForStores(stores.stream().map(Store::id).toList()),
                compact ? List.of() : audits.findFor(user),
                "live");
    }

    public record Overview(
            long totalProducts,
            AuditRepository.Totals totals,
            List<AuditRepository.DayCount> days,
            List<AuditEntry> recent) {}

    @GetMapping("/overview")
    public Overview overview(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "UTC") String zone) {
        ZoneId timezone;
        try {
            timezone = ZoneId.of(zone);
        } catch (DateTimeException ex) {
            throw ApiException.badRequest("Invalid time zone.");
        }
        var summary = audits.overview(user, timezone);
        return new Overview(
                products.countForStores(access.stores(user).stream().map(Store::id).toList()),
                summary.totals(),
                summary.days(),
                summary.recent());
    }
}
