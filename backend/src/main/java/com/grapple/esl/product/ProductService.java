package com.grapple.esl.product;

import com.grapple.esl.audit.AuditRepository;
import com.grapple.esl.audit.AuditService;
import com.grapple.esl.auth.*;
import com.grapple.esl.common.ApiException;
import com.grapple.esl.integration.*;
import com.grapple.esl.store.Store;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProductService {
    public record Submission(String id, String status, String message, Integer httpStatus, String responseBody, String mode) {}
    private final AccessService access;
    private final ProductRepository products;
    private final CsvParser parser;
    private final CsvGateway gateway;
    private final VusionProperties properties;
    private final AuditService audit;
    private final AuditRepository audits;
    private final TransactionTemplate transactions;

    public ProductService(AccessService access, ProductRepository products, CsvParser parser, CsvGateway gateway,
                          VusionProperties properties, AuditService audit, AuditRepository audits, TransactionTemplate transactions) {
        this.access=access;this.products=products;this.parser=parser;this.gateway=gateway;this.properties=properties;
        this.audit=audit;this.audits=audits;this.transactions=transactions;
    }

    public Submission publishProduct(UserAccount user,String storeId,String existingCode,Map<String,String> fields,String mockOutcome) {
        access.requireStore(user,storeId);
        if(fields==null||fields.isEmpty()) throw ApiException.badRequest("Provide product fields.");
        Map<String,String> submitted=new LinkedHashMap<>();
        fields.forEach((name,value)->submitted.put(name,value==null?"":value));
        String code=fields.entrySet().stream().filter(entry->entry.getKey().equalsIgnoreCase("Iten Code")||entry.getKey().equalsIgnoreCase("Item Code"))
            .map(entry->entry.getValue()==null?"":entry.getValue().trim()).findFirst().orElse("");
        if(existingCode!=null) {
            if(!code.isEmpty()&&!existingCode.equals(code)) throw ApiException.badRequest("The item code cannot be changed.");
            if(code.isEmpty()) submitted.put(CsvParser.CODE,existingCode);
            code=existingCode;
        }
        return importFile(user,storeId,"product-"+code+".csv",parser.encodeProduct(submitted),existingCode==null?"create":"edit",mockOutcome);
    }

    public Submission importFile(UserAccount user,String storeId,String filename,byte[] content,String source,String mockOutcome) {
        Store store=access.requireStore(user,storeId);
        String action="edit".equals(source)?"Product edit":"create".equals(source)?"Product create":"CSV upload";
        String safeName=filename==null?"products.csv":filename.substring(0,Math.min(255,filename.length()));
        String id=audit.startImport(user,store,safeName,action,properties.mode());
        List<CsvParser.Row> rows;
        try {
            rows=parser.parse(content);
            if("create".equals(source)||"edit".equals(source)) {
                if(rows.size()!=1) throw ApiException.badRequest("A product form must submit exactly one item.");
                boolean exists=products.exists(storeId,rows.getFirst().code());
                if("create".equals(source)&&exists) throw ApiException.badRequest("This item code already exists. Edit the existing product.");
                if("edit".equals(source)&&!exists) throw ApiException.badRequest("The product no longer exists.");
            }
        }
        catch (ApiException ex) {
            IntegrationResult result=new IntegrationResult("Validation failed",null,"",ex.getMessage(),properties.mode());
            audits.finish(id,0,result);
            return result(id,result);
        }
        IntegrationResult remote;
        try { remote=gateway.submit(store,content,mockOutcome); }
        catch (RuntimeException ex) {
            remote=new IntegrationResult("Unknown",null,"","Submission could not be completed; check the audit record before retrying.",properties.mode());
        }
        final IntegrationResult outcome=remote;
        try {
            transactions.executeWithoutResult(status -> {
                if(outcome.accepted()) {
                    products.lockStore(storeId);
                    rows.forEach(row->products.merge(storeId,row));
                }
                audits.finish(id,rows.size(),outcome);
            });
        } catch (RuntimeException ex) {
            IntegrationResult failed=new IntegrationResult("Unknown",outcome.httpStatus(),outcome.responseBody(),
                "The vendor response was received, but local persistence failed. Reconcile before retrying.",properties.mode());
            audits.finish(id,rows.size(),failed);
            return result(id,failed);
        }
        return result(id,outcome);
    }
    private Submission result(String id,IntegrationResult result) {
        return new Submission(id,result.status(),result.message(),result.httpStatus(),result.responseBody(),result.mode());
    }
}
