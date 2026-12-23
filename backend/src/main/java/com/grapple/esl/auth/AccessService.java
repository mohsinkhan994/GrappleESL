package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.CompanyRepository;
import com.grapple.esl.store.Store;
import com.grapple.esl.store.StoreRepository;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class AccessService {
    private final UserRepository users;
    private final StoreRepository stores;
    private final CompanyRepository companies;
    public AccessService(UserRepository users, StoreRepository stores, CompanyRepository companies) { this.users=users; this.stores=stores; this.companies=companies; }
    public UserAccount user(Jwt jwt) {
        return users.find(jwt.getSubject()).filter(u -> !u.disabled() && (u.admin() || companies.isActive(u.companyId()))).orElseThrow(ApiException::forbidden);
    }
    public void requireAdmin(UserAccount user) { if (!user.admin()) throw ApiException.forbidden(); }
    public void requireCompanyManager(UserAccount user, String companyId) {
        if (!user.admin() && !(user.companyAdmin() && java.util.Objects.equals(user.companyId(), companyId))) throw ApiException.forbidden();
    }
    public void requirePublisher(UserAccount user) {
        if (!user.canPublish()) throw ApiException.forbidden();
    }
    public boolean canAccess(UserAccount user, Store store) {
        return user.admin() || store.companyId().equals(user.companyId()) && (user.storeId()==null || user.storeId().equals(store.id()));
    }
    public Store requireStore(UserAccount user, String id) {
        return stores.find(id).filter(store -> canAccess(user,store)).orElseThrow(ApiException::forbidden);
    }
    public void requireActiveCompany(Store store) {
        if (!companies.isActive(store.companyId())) throw ApiException.badRequest("This company is inactive. Activate it before publishing products.");
    }
    public List<Store> stores(UserAccount user) { return stores.findAll().stream().filter(store -> canAccess(user,store)).toList(); }
}
