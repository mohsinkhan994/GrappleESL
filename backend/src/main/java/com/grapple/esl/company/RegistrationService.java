package com.grapple.esl.company;

import com.grapple.esl.auth.*;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.store.StoreRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    public record Request(
            @NotNull @Valid CompanyRequest company,
            @NotBlank @Size(max = 200) String adminName,
            @NotBlank @Email @Size(max = 254) String adminEmail,
            @NotBlank @Size(min = 12, max = 128) String password) {}

    private final CompanyRepository companies;
    private final CompanyService profiles;
    private final UserRepository users;
    private final AccountFactory accounts;
    private final AccessService access;
    private final StoreRepository stores;

    public RegistrationService(
            CompanyRepository companies,
            CompanyService profiles,
            UserRepository users,
            AccountFactory accounts,
            AccessService access,
            StoreRepository stores) {
        this.companies = companies;
        this.profiles = profiles;
        this.users = users;
        this.accounts = accounts;
        this.access = access;
        this.stores = stores;
    }

    @Transactional
    public void register(Request request) {
        CompanyRequest details = request.company();
        profiles.validate(details);
        if (details.commercialRegistrationNumber() == null
                || details.commercialRegistrationNumber().isBlank()
                || details.registeredAddress() == null
                || details.registeredAddress().isBlank()
                || details.contactPhone() == null
                || details.contactPhone().isBlank()) {
            throw ApiException.badRequest(
                    "Commercial registration number, registered address and phone are required.");
        }
        String now = Instant.now().toString();
        Company company =
                profiles.profile(UUID.randomUUID().toString(), now, false, "pending", details);
        try {
            companies.insert(company);
            users.insert(
                    accounts.create(
                            request.adminName(),
                            request.adminEmail(),
                            request.password(),
                            "company_admin",
                            company.id(),
                            null));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "A registration or account already exists for these details.");
        }
    }

    @Transactional
    public Company review(UserAccount actor, String id, String decision) {
        access.requireAdmin(actor);
        if (!java.util.Set.of("approved", "rejected", "released").contains(decision))
            throw ApiException.badRequest("Choose approve, reject or release.");
        Company company =
                companies
                        .findForUpdate(id)
                        .orElseThrow(() -> ApiException.notFound("Company not found."));
        if ("released".equals(decision)) {
            if (!"rejected".equals(company.registrationStatus())
                    || company.active()
                    || stores.existsForCompany(id)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "Only rejected registrations without stores can be released.");
            }
            users.releaseCompanyRegistration(id);
        } else if (!"pending".equals(company.registrationStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "This application has already been reviewed.");
        }
        companies.review(id, decision, actor.id(), Instant.now().toString());
        return companies.find(id).orElseThrow();
    }
}
