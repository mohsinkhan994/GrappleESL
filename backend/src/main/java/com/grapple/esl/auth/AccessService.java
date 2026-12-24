package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.CompanyRepository;
import com.grapple.esl.store.Store;
import com.grapple.esl.store.StoreRepository;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;

@Service
public class AccessService {
    private final UserRepository users;
    private final StoreRepository stores;
    private final CompanyRepository companies;

    public AccessService(
            UserRepository users, StoreRepository stores, CompanyRepository companies) {
        this.users = users;
        this.stores = stores;
        this.companies = companies;
    }

    public UserAccount authenticate(Jwt jwt) {
        if (jwt.getId() == null
                || jwt.getSubject() == null
                || jwt.getExpiresAt() == null
                || !users.sessionActive(
                        jwt.getId(), jwt.getSubject(), System.currentTimeMillis() / 1000)) {
            throw new InvalidBearerTokenException("Session expired or revoked");
        }
        UserAccount user =
                users.find(jwt.getSubject())
                        .filter(
                                u ->
                                        !u.disabled()
                                                && (u.admin() || companies.isActive(u.companyId())))
                        .orElseThrow(
                                () ->
                                        new InvalidBearerTokenException(
                                                "Session expired or revoked"));
        return new UserAccount(
                user.id(),
                user.email(),
                user.name(),
                user.initials(),
                user.role(),
                user.companyId(),
                user.storeId(),
                null,
                user.disabled(),
                0,
                0);
    }

    public void requireAdmin(UserAccount user) {
        if (!user.admin()) throw ApiException.forbidden();
    }

    public void requireCompanyManager(UserAccount user, String companyId) {
        if (!user.admin()
                && !(user.companyAdmin() && java.util.Objects.equals(user.companyId(), companyId)))
            throw ApiException.forbidden();
    }

    public void requirePublisher(UserAccount user) {
        if (!user.canPublish()) throw ApiException.forbidden();
    }

    public boolean canAccess(UserAccount user, Store store) {
        return user.admin()
                || store.companyId().equals(user.companyId())
                        && (user.storeId() == null || user.storeId().equals(store.id()));
    }

    public Store requireStore(UserAccount user, String id) {
        return stores.find(id)
                .filter(store -> canAccess(user, store))
                .orElseThrow(ApiException::forbidden);
    }

    public void requireActiveCompany(Store store) {
        if (!companies.isActive(store.companyId()))
            throw ApiException.badRequest(
                    "This company is inactive. Activate it before publishing products.");
    }

    public List<Store> stores(UserAccount user) {
        if (user.admin()) return stores.findAll();
        if (user.storeId() != null)
            return stores.find(user.storeId()).filter(store -> canAccess(user, store)).stream()
                    .toList();
        return stores.findForCompany(user.companyId());
    }
}
