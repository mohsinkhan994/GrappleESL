package com.grapple.esl.integration;

public record IntegrationResult(
        String status, Integer httpStatus, String responseBody, String message, String mode) {
    public boolean accepted() {
        return "Accepted".equals(status);
    }
}
