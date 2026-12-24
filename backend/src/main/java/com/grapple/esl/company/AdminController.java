package com.grapple.esl.company;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.store.Store;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AdminController {
    public record CompanyStatusRequest(Boolean active) {}

    public record StoreRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,120}") String id,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2048) String apiUrl) {}

    public record UpdateStore(
            @NotBlank @Size(max = 200) String name, @Size(max = 2048) String apiUrl) {}

    private final CompanyService companies;
    private final RegistrationService registrations;

    public AdminController(CompanyService companies, RegistrationService registrations) {
        this.companies = companies;
        this.registrations = registrations;
    }

    public record ReviewRequest(@NotBlank String decision) {}

    @PatchMapping("/companies/{id}/review")
    public Company review(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @Valid @RequestBody ReviewRequest request) {
        return registrations.review(user, id, request.decision());
    }

    @PostMapping("/companies")
    public Company create(
            @AuthenticationPrincipal UserAccount user, @RequestBody CompanyRequest request) {
        return companies.create(user, request);
    }

    @PutMapping("/companies/{id}")
    public Company update(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @RequestBody CompanyRequest request) {
        return companies.update(user, id, request);
    }

    @PatchMapping("/companies/{id}/status")
    public Company status(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @RequestBody CompanyStatusRequest request) {
        return companies.setActive(user, id, request.active());
    }

    @PostMapping("/companies/{companyId}/stores")
    public Store createStore(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String companyId,
            @Valid @RequestBody StoreRequest request) {
        return companies.createStore(
                user, companyId, request.id(), request.name(), request.apiUrl());
    }

    @PutMapping("/stores/{id}")
    public Store updateStore(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String id,
            @Valid @RequestBody UpdateStore request) {
        return companies.updateStore(user, id, request.name(), request.apiUrl());
    }
}
