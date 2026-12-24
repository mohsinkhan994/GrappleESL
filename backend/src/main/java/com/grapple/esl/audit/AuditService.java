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

    public AuditService(AuditRepository repository, CompanyRepository companies) {
        this.repository = repository;
        this.companies = companies;
    }

    public String startImport(
            UserAccount actor, Store store, String filename, String source, String mode) {
        String id = UUID.randomUUID().toString();
        String customer =
                companies
                        .find(store.companyId())
                        .map(company -> company.name())
                        .orElse("GrappleESL");
        repository.insert(
                new AuditEntry(
                        id,
                        store.companyId(),
                        store.id(),
                        customer,
                        actor.name(),
                        actor.email(),
                        filename,
                        0,
                        "Pending",
                        Instant.now().toString(),
                        "Submission recorded; awaiting outcome.",
                        source,
                        null,
                        null,
                        mode),
                store.apiUrl());
        return id;
    }
}
