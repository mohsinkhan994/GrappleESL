package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.store.Store;
import com.grapple.esl.store.StoreRepository;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class AccessService {
    private final UserRepository users;
    private final StoreRepository stores;
    public AccessService(UserRepository users, StoreRepository stores) { this.users=users; this.stores=stores; }
    public UserAccount user(Jwt jwt) {
        return users.find(jwt.getSubject()).filter(u -> !u.disabled()).orElseThrow(ApiException::forbidden);
    }
    public void requireAdmin(UserAccount user) { if (!user.admin()) throw ApiException.forbidden(); }
    public boolean canAccess(UserAccount user, Store store) {
        return user.admin() || store.companyId().equals(user.companyId()) && (user.storeId()==null || user.storeId().equals(store.id()));
    }
    public Store requireStore(UserAccount user, String id) {
        return stores.find(id).filter(store -> canAccess(user,store)).orElseThrow(ApiException::forbidden);
    }
    public List<Store> stores(UserAccount user) { return stores.findAll().stream().filter(store -> canAccess(user,store)).toList(); }
}
