package com.grapple.esl.audit;

import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;

public record AuditEntry(String id, String companyId, String store, String customer, String actor,
                        String actualUser, String filename, int count, String status, String created,
                        String response, String source, Integer httpStatus, String responseBody, String mode,
                        String processingStatus, ImportStatus processing, String processingCheckedAt,
                        String processingCheckError, String catalogueStatus, String catalogueNote) {
    public AuditEntry(String id, String companyId, String store, String customer, String actor,
                      String actualUser, String filename, int count, String status, String created,
                      String response, String source, Integer httpStatus, String responseBody, String mode) {
        this(id,companyId,store,customer,actor,actualUser,filename,count,status,created,response,source,httpStatus,
            responseBody,mode,null,null,null,null,null,null);
    }
}
