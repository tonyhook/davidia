package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AccountSessionTest {
    @Test
    void loginUsesTheCurrentAccountSessionVersion() {
        var accounts = new BusinessFixtures();
        accounts.seedBusiness(1, "alpha", "business-test");
        accounts.jdbc.sql("UPDATE iam_user SET session_version = 7").update();

        var auth = accounts.login("alpha.localhost");
        var principal = (AccountPrincipal) auth.getPrincipal();
        assertEquals(7L, principal.sessionVersion());
        assertTrue(accounts.access.roles(auth, "alpha.localhost").isPresent());
        assertTrue(accounts.access.profile(principal, "alpha.localhost").isPresent());
    }

    @Test
    void reactivationDoesNotRestoreAnOldSession() {
        var accounts = new BusinessFixtures();
        accounts.seedBusiness(1, "alpha", "business-test");
        var auth = accounts.login("alpha.localhost");
        var p = (AccountPrincipal) auth.getPrincipal();
        accounts.jdbc.sql("""
                UPDATE iam_user
                SET enabled = FALSE, session_version = session_version + 1
                """).update();
        assertTrue(accounts.access.login("alpha.localhost", "admin").isEmpty());
        accounts.jdbc.sql("UPDATE iam_user SET enabled = TRUE").update();
        assertTrue(accounts.access.roles(auth, "alpha.localhost").isEmpty());
        assertTrue(accounts.access.profile(p, "alpha.localhost").isEmpty());
        assertTrue(accounts.login("alpha.localhost").isAuthenticated());
    }
}
