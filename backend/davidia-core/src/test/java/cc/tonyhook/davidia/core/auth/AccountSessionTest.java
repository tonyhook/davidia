package cc.tonyhook.davidia.core.auth;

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
    void domainAndAccountVersionsAreCheckedIndependently() {
        var accounts = new BusinessFixtures();
        accounts.seedBusiness(1, "alpha", "business-test");
        String host = "alpha.localhost";
        accounts.jdbc.sql("UPDATE iam_user SET session_version = 7").update();
        accounts.jdbc.sql("UPDATE biz_domain SET session_version = 3").update();

        var login = accounts.login(host);
        var principal = (AccountPrincipal) login.getPrincipal();
        assertEquals(7L, principal.sessionVersion());
        assertEquals(3L, principal.bizSessionVersion());
        assertTrue(accounts.access.profile(principal, host).isPresent());

        accounts.jdbc.sql("UPDATE biz_domain SET session_version = 4").update();
        assertTrue(accounts.access.roles(login, host).isEmpty());
        assertTrue(accounts.access.profile(principal, host).isEmpty());
        assertTrue(accounts.allowed(accounts.login(host), host));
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
