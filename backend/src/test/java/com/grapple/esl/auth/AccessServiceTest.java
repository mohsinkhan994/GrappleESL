package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.store.Store;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AccessServiceTest {
    private final AccessService access = new AccessService(null, null, null);
    private final Store first = new Store("first", "company-a", "A", "First", null, "");
    private final Store second = new Store("second", "company-a", "A", "Second", null, "");
    private final Store other = new Store("other", "company-b", "B", "Other", null, "");

    private UserAccount account(String role, String company, String store) {
        return new UserAccount(
                role,
                "user@example.test",
                "Test User",
                "TU",
                role,
                company,
                store,
                "",
                false,
                0,
                0);
    }

    @Test
    void companyAdminCanManageOnlyOwnCompany() {
        UserAccount admin = account("company_admin", "company-a", null);
        assertTrue(access.canAccess(admin, first));
        assertTrue(access.canAccess(admin, second));
        assertFalse(access.canAccess(admin, other));
        assertDoesNotThrow(() -> access.requireCompanyManager(admin, "company-a"));
        assertThrows(ApiException.class, () -> access.requireCompanyManager(admin, "company-b"));
        assertThrows(ApiException.class, () -> access.requireAdmin(admin));
    }

    @Test
    void storeRolesRemainScopedAndViewerCannotPublish() {
        UserAccount manager = account("store_manager", "company-a", "first");
        UserAccount viewer = account("viewer", "company-a", "first");
        for (UserAccount user :
                new UserAccount[] {manager, viewer, account("customer", "company-a", "first")}) {
            assertTrue(access.canAccess(user, first));
            assertFalse(access.canAccess(user, second));
            assertFalse(access.canAccess(user, other));
            assertThrows(ApiException.class, () -> access.requireCompanyManager(user, "company-a"));
        }
        assertDoesNotThrow(() -> access.requirePublisher(manager));
        assertThrows(ApiException.class, () -> access.requirePublisher(viewer));
        assertTrue(access.canAccess(account("admin", null, null), other));
    }
}
