package com.grapple.esl.common;

import com.grapple.esl.audit.*;
import com.grapple.esl.auth.*;
import com.grapple.esl.company.*;
import com.grapple.esl.integration.VusionProperties;
import com.grapple.esl.product.*;
import com.grapple.esl.store.Store;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceController {
    public record Persona(String id,String name,String email,String customer,String store,String role,String initials) {}
    public record Workspace(Persona persona,List<Company> companies,List<Store> stores,List<Product> products,List<AuditEntry> logs,String mode) {}
    private final AccessService access;
    private final CompanyRepository companies;
    private final ProductRepository products;
    private final AuditRepository audits;
    private final VusionProperties integration;
    public WorkspaceController(AccessService access,CompanyRepository companies,ProductRepository products,AuditRepository audits,VusionProperties integration) {
        this.access=access;this.companies=companies;this.products=products;this.audits=audits;this.integration=integration;
    }
    @GetMapping public Workspace get(@AuthenticationPrincipal Jwt jwt) {
        UserAccount user=access.user(jwt);
        List<Store> stores=access.stores(user);
        List<Company> visible=user.admin()?companies.findAll():companies.find(user.companyId()).stream().toList();
        Persona persona=new Persona(user.id(),user.name(),user.email(),user.admin()?"GrappleESL":visible.getFirst().name(),
            user.storeId()==null?(stores.isEmpty()?"":stores.getFirst().id()):user.storeId(),user.role(),user.initials());
        return new Workspace(persona,visible,stores,products.findForStores(stores.stream().map(Store::id).toList()),audits.findFor(user),integration.mode());
    }
}
