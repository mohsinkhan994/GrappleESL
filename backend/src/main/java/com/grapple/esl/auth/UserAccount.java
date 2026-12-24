package com.grapple.esl.auth;

public record UserAccount(
        String id,
        String email,
        String name,
        String initials,
        String role,
        String companyId,
        String storeId,
        String passwordHash,
        boolean disabled,
        int failedAttempts,
        long lockedUntil) {
    public boolean admin() {
        return "admin".equals(role);
    }

    public boolean companyAdmin() {
        return "company_admin".equals(role);
    }

    public boolean canPublish() {
        return admin() || companyAdmin() || "store_manager".equals(role) || "customer".equals(role);
    }
}
