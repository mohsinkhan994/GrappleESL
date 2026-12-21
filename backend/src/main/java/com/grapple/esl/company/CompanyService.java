package com.grapple.esl.company;

import com.grapple.esl.audit.AuditService;
import com.grapple.esl.auth.*;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.VusionProperties;
import com.grapple.esl.store.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {
    private final CompanyRepository companies;
    private final StoreRepository stores;
    private final AccessService access;
    private final AuditService audit;
    private final VusionProperties integration;
    public CompanyService(CompanyRepository companies,StoreRepository stores,AccessService access,AuditService audit,VusionProperties integration) {
        this.companies=companies;this.stores=stores;this.access=access;this.audit=audit;this.integration=integration;
    }
    @Transactional public Company create(UserAccount actor,String name) {
        access.requireAdmin(actor);
        Company company=new Company(UUID.randomUUID().toString(),name.trim(),Instant.now().toString());
        companies.insert(company);
        audit.record(actor,company.id(),null,company.name(),0,"Company created","Completed","Company created.",null);
        return company;
    }
    @Transactional public Store createStore(UserAccount actor,String companyId,String id,String name,String url) {
        access.requireAdmin(actor);
        Company company=companies.find(companyId).orElseThrow(()->ApiException.notFound("Company not found."));
        String endpoint=integration.validateEndpoint(url.trim()).toString();
        Store store=new Store(id.trim(),company.id(),company.name(),name.trim(),endpoint,Instant.now().toString());
        stores.insert(store);
        audit.record(actor,company.id(),store.id(),store.name(),0,"Store created","Completed","Store and API endpoint configured.",null);
        return store;
    }
    @Transactional public Store updateStore(UserAccount actor,String id,String name,String url) {
        access.requireAdmin(actor);
        Store previous=stores.find(id).orElseThrow(()->ApiException.notFound("Store not found."));
        Store store=new Store(id,previous.companyId(),previous.company(),name.trim(),integration.validateEndpoint(url.trim()).toString(),previous.created());
        stores.update(store);
        audit.record(actor,store.companyId(),store.id(),store.name(),0,"Store updated","Completed","Store settings updated.",null);
        return store;
    }
}
