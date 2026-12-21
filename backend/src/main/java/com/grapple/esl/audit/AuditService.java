package com.grapple.esl.audit;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.company.CompanyRepository;
import com.grapple.esl.store.Store;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditRepository repository;
    private final CompanyRepository companies;
    public AuditService(AuditRepository repository, CompanyRepository companies) { this.repository=repository;this.companies=companies; }
    public String record(UserAccount actor, String companyId, String storeId, String filename, int count,
                         String source, String status, String message, String mode) {
        String id=UUID.randomUUID().toString();
        String customer=companyId==null?"GrappleESL":companies.find(companyId).map(c->c.name()).orElse("GrappleESL");
        repository.insert(new AuditEntry(id,companyId,storeId,customer,actor.name(),actor.email(),filename,count,status,
            Instant.now().toString(),message,source,null,null,mode));
        return id;
    }
    public String startImport(UserAccount actor, Store store, String filename, String source, String mode) {
        return record(actor,store.companyId(),store.id(),filename,0,source,"Pending","Submission recorded; awaiting outcome.",mode);
    }
}
