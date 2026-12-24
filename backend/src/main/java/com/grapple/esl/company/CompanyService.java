package com.grapple.esl.company;

import com.grapple.esl.auth.*;
import com.grapple.esl.audit.AuditRepository;
import java.util.Objects;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionProperties;
import com.grapple.esl.store.*;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {
    private final CompanyRepository companies;
    private final StoreRepository stores;
    private final AccessService access;
    private final VusionProperties integration;
    private final Validator validator;
    private final TransactionTemplate transactions;
    private final UserRepository users;
    private final AuditRepository audits;

    public CompanyService(
            CompanyRepository companies,
            StoreRepository stores,
            AccessService access,
            VusionProperties integration,
            Validator validator,
            TransactionTemplate transactions,
            UserRepository users,
            AuditRepository audits) {
        this.companies = companies;
        this.stores = stores;
        this.access = access;
        this.integration = integration;
        this.validator = validator;
        this.transactions = transactions;
        this.users = users;
        this.audits = audits;
    }

    public Company create(UserAccount actor, CompanyRequest request) {
        return mutate(
                actor,
                () -> {
                    validate(request);
                    String now = Instant.now().toString();
                    Company company =
                            profile(UUID.randomUUID().toString(), now, true, "approved", request);
                    companies.insert(company);
                    return company;
                });
    }

    public Company update(UserAccount actor, String id, CompanyRequest request) {
        return mutate(
                actor,
                () -> {
                    validate(request);
                    Company previous =
                            companies
                                    .findForUpdate(id)
                                    .orElseThrow(() -> ApiException.notFound("Company not found."));
                    if ("released".equals(previous.registrationStatus()))
                        throw ApiException.badRequest(
                                "Released registrations are retained as history.");
                    Company company =
                            profile(
                                    id,
                                    previous.created(),
                                    previous.active(),
                                    previous.registrationStatus(),
                                    request);
                    companies.update(company);
                    return company;
                });
    }

    public Company setActive(UserAccount actor, String id, Boolean active) {
        return mutate(
                actor,
                () -> {
                    if (active == null) throw ApiException.badRequest("Provide an active status.");
                    Company company =
                            companies
                                    .findForUpdate(id)
                                    .orElseThrow(() -> ApiException.notFound("Company not found."));
                    if (!"approved".equals(company.registrationStatus()))
                        throw ApiException.badRequest(
                                "Review the registration before changing company access.");
                    if (company.active().equals(active)) return company;
                    companies.updateStatus(id, active, Instant.now().toString());
                    if (!active) users.revokeCompanySessions(id);
                    return companies.find(id).orElseThrow();
                });
    }

    private Company mutate(UserAccount actor, Supplier<Company> change) {
        access.requireAdmin(actor);
        try {
            return transactions.execute(status -> change.get());
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "A company with that name or commercial registration number already exists.");
        }
    }

    void validate(CompanyRequest request) {
        if (request == null) throw ApiException.badRequest("Provide company details.");
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();
            throw ApiException.badRequest(
                    violation.getPropertyPath() + " " + violation.getMessage());
        }
        if (request.registrationDate() != null
                && request.registrationExpiryDate() != null
                && request.registrationExpiryDate().isBefore(request.registrationDate())) {
            throw ApiException.badRequest(
                    "Registration expiry must be on or after the registration date.");
        }
    }

    Company profile(
            String id,
            String created,
            boolean active,
            String registrationStatus,
            CompanyRequest request) {
        return new Company(
                id,
                request.name().trim(),
                created,
                clean(request.tradeNameArabic()),
                clean(request.commercialRegistrationNumber()),
                clean(request.commercialPermitNumber()),
                clean(request.establishmentId()),
                clean(request.legalForm()),
                clean(request.businessActivity()),
                request.registrationDate(),
                request.registrationExpiryDate(),
                request.capitalQar(),
                clean(request.registeredAddress()),
                clean(request.contactEmail()),
                clean(request.contactPhone()),
                active,
                Instant.now().toString(),
                registrationStatus);
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Transactional
    public Store createStore(
            UserAccount actor, String companyId, String id, String name, String url) {
        access.requireCompanyManager(actor, companyId);
        Company company =
                companies
                        .findForUpdate(companyId)
                        .orElseThrow(() -> ApiException.notFound("Company not found."));
        if (!company.active())
            throw ApiException.badRequest("Activate this company before adding stores.");
        if (!actor.admin() && url != null && !url.isBlank()) throw ApiException.forbidden();
        String endpoint = endpoint(url);
        if (endpoint != null)
            stores.requireUniqueVendorStore(integration.vendorStoreId(endpoint), id.trim());
        Store store =
                new Store(
                        id.trim(),
                        company.id(),
                        company.name(),
                        name.trim(),
                        endpoint,
                        Instant.now().toString());
        stores.insert(store);
        return store;
    }

    @Transactional
    public Store updateStore(UserAccount actor, String id, String name, String url) {
        access.requireStore(actor, id);
        Store previous = stores.findForUpdate(id).orElseThrow(ApiException::forbidden);
        access.requireCompanyManager(actor, previous.companyId());
        if (!actor.admin()) {
            if (url != null) throw ApiException.forbidden();
            if (!companies.isActive(previous.companyId()))
                throw ApiException.badRequest("Activate this company before updating stores.");
            stores.updateName(id, name.trim());
            return stores.find(id).orElseThrow();
        }
        String endpoint = endpoint(url);
        if (!Objects.equals(endpoint, previous.apiUrl()) && audits.hasUnresolved(id))
            throw ApiException.badRequest(
                    "Reconcile the current submission before changing the Vusion endpoint.");
        if (endpoint != null)
            stores.requireUniqueVendorStore(integration.vendorStoreId(endpoint), id);
        Store store =
                new Store(
                        id,
                        previous.companyId(),
                        previous.company(),
                        name.trim(),
                        endpoint,
                        previous.created());
        stores.update(store);
        return store;
    }

    private String endpoint(String url) {
        return url == null || url.isBlank()
                ? null
                : integration.validateFileEndpoint(url.trim()).toString();
    }
}
