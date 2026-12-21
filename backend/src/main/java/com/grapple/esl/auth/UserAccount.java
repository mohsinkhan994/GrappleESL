package com.grapple.esl.auth;

public record UserAccount(String id, String email, String name, String initials, String role, String companyId, String storeId,
                          String passwordHash, boolean disabled, int failedAttempts, long lockedUntil) {
    public boolean admin() { return role.equals("admin"); }
}
