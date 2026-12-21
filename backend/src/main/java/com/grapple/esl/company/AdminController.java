package com.grapple.esl.company;

import com.grapple.esl.auth.AccessService;
import com.grapple.esl.store.Store;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AdminController {
    public record CompanyRequest(@NotBlank @Size(max=200) String name) {}
    public record StoreRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9._-]{1,120}") String id,@NotBlank @Size(max=200) String name,@NotBlank @Size(max=2048) String apiUrl) {}
    public record UpdateStore(@NotBlank @Size(max=200) String name,@NotBlank @Size(max=2048) String apiUrl) {}
    private final CompanyService companies;
    private final AccessService access;
    public AdminController(CompanyService companies,AccessService access) { this.companies=companies;this.access=access; }
    @PostMapping("/companies") public Company create(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody CompanyRequest request) { return companies.create(access.user(jwt),request.name()); }
    @PostMapping("/companies/{companyId}/stores") public Store createStore(@AuthenticationPrincipal Jwt jwt,@PathVariable String companyId,@Valid @RequestBody StoreRequest request) {
        return companies.createStore(access.user(jwt),companyId,request.id(),request.name(),request.apiUrl());
    }
    @PutMapping("/stores/{id}") public Store updateStore(@AuthenticationPrincipal Jwt jwt,@PathVariable String id,@Valid @RequestBody UpdateStore request) {
        return companies.updateStore(access.user(jwt),id,request.name(),request.apiUrl());
    }
}
