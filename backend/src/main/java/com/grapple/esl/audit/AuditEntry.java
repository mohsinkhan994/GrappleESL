package com.grapple.esl.audit;

public record AuditEntry(String id, String companyId, String store, String customer, String actor,
                        String actualUser, String filename, int count, String status, String created,
                        String response, String source, Integer httpStatus, String responseBody, String mode) {}
