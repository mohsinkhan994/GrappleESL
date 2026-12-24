package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.CompanyRepository;
import com.grapple.esl.store.StoreRepository;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserManagementService {
    public record Request(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 128) String password,
            @NotBlank String role,
            @NotBlank String companyId,
            String storeId) {}

    public record Member(
            String id,
            String name,
            String email,
            String role,
            String companyId,
            String storeId,
            boolean disabled) {
        static Member from(UserAccount account) {
            return new Member(
                    account.id(),
                    account.name(),
                    account.email(),
                    account.role(),
                    account.companyId(),
                    account.storeId(),
                    account.disabled());
        }
    }

    private final UserRepository users;
    private final CompanyRepository companies;
    private final StoreRepository stores;
    private final AccountFactory accounts;
    private final AccessService access;

    public UserManagementService(
            UserRepository users,
            CompanyRepository companies,
            StoreRepository stores,
            AccountFactory accounts,
            AccessService access) {
        this.users = users;
        this.companies = companies;
        this.stores = stores;
        this.accounts = accounts;
        this.access = access;
    }

    public List<Member> list(UserAccount actor) {
        access.requireCompanyManager(actor, actor.companyId());
        List<UserAccount> visible =
                actor.admin() ? users.findAll() : users.findForCompany(actor.companyId());
        return visible.stream().map(Member::from).toList();
    }

    @Transactional
    public Member create(UserAccount actor, Request request) {
        access.requireCompanyManager(actor, request.companyId());
        if (!Set.of("company_admin", "store_manager", "viewer").contains(request.role())
                || (!actor.admin() && "company_admin".equals(request.role())))
            throw ApiException.forbidden();
        var company =
                companies
                        .findForUpdate(request.companyId())
                        .orElseThrow(() -> ApiException.notFound("Company not found."));
        if (!company.active() || !"approved".equals(company.registrationStatus()))
            throw ApiException.badRequest("Company must be approved and active.");
        String storeId =
                request.storeId() == null || request.storeId().isBlank() ? null : request.storeId();
        if ("company_admin".equals(request.role()) && storeId != null
                || "store_manager".equals(request.role()) && storeId == null) {
            throw ApiException.badRequest(
                    "Choose a store for store managers; company admins have company-wide access.");
        }
        if (storeId != null)
            stores.find(storeId)
                    .filter(store -> store.companyId().equals(company.id()))
                    .orElseThrow(ApiException::forbidden);
        UserAccount member =
                accounts.create(
                        request.name(),
                        request.email(),
                        request.password(),
                        request.role(),
                        company.id(),
                        storeId);
        users.insert(member);
        return Member.from(member);
    }

    @Transactional
    public Member setDisabled(UserAccount actor, String id, Boolean disabled) {
        if (disabled == null) throw ApiException.badRequest("Provide an account status.");
        UserAccount member = users.find(id).orElseThrow(ApiException::forbidden);
        access.requireCompanyManager(actor, member.companyId());
        if (member.admin() || actor.id().equals(id) || (!actor.admin() && member.companyAdmin()))
            throw ApiException.forbidden();
        if (member.companyId() != null
                && companies
                        .findForUpdate(member.companyId())
                        .filter(company -> "released".equals(company.registrationStatus()))
                        .isPresent()) {
            throw ApiException.badRequest(
                    "Released registrations cannot be reactivated. Register the company again.");
        }
        users.setDisabled(id, disabled);
        if (disabled) users.revokeUserSessions(id);
        return Member.from(users.find(id).orElseThrow());
    }
}
