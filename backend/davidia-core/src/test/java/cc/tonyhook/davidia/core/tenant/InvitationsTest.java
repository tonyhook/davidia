package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.tenant.Invitations.CreateInvitation;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateTenant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class InvitationsTest {
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private MembershipService service;
    private JdbcClient jdbc;
    private long tenant;
    private Workspaces.Scope scope;
    private long teacher;
    private long operator;
    private long foreign;
    private long editorUser;
    private Invitations invitations;
    private long role;

    @BeforeEach
    void setup() {
        var fixtures = new BusinessFixtures();
        fixtures.register(context);
        context.register(TenantManagementTest.Security.class,
                TenantRepository.class,
                TenantManagementService.class,
                MemberRepository.class,
                MembershipService.class,
                Workspaces.class,
                InvitationRepository.class,
                Invitations.class);
        context.refresh();

        jdbc = context.getBean(JdbcClient.class);
        service = context.getBean(MembershipService.class);
        long namespace = fixtures.seedBusiness(1, "alpha", "business-test");
        var tenants = context.getBean(TenantManagementService.class);
        operator = tenants.candidates(1, namespace).getFirst().id();
        tenant = tenants
                .create(1,
                        new CreateTenant("School", namespace, "teacher", "business-test", null))
                .id();
        teacher = jdbc.sql("SELECT id FROM iam_user WHERE username = 'teacher'")
                .query(Long.class)
                .single();
        scope = new Workspaces(jdbc).requireScope(teacher, tenant);
        long beta = fixtures.seedBusiness(2, "beta", "business-test");
        foreign = tenants.candidates(2, beta).getFirst().id();
        invitations = context.getBean(Invitations.class);
        role = new AccessRepository(jdbc).insert(new AccessRepository.Owner(tenant, true),
                AccessRepository.Kind.ROLE,
                "Reader");
    }

    @AfterEach
    void close() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void previewDoesNotConsumeALinkAndOnlyEligibleAccountsCanJoin() {
        var token = issue(true, false);
        assertThrows(AccessDeniedException.class, () -> invitations.accept(teacher, token));
        assertThrows(AccessDeniedException.class, () -> invitations.accept(foreign, token));
        assertEquals("School", invitations.preview(operator, token).invitation().tenant());
        assertEquals(1, invitations.preview(operator, token).roles().size());

        invitations.accept(operator, token);
        assertThrows(ResourceConflictException.class,
                () -> invitations.accept(operator, token));
        var joined = new Workspaces(jdbc).requireScope(operator, tenant);
        assertTrue(new InvitationRepository(jdbc).administrator(tenant, joined.memberId()));
        assertEquals(1,
                jdbc.sql("SELECT COUNT(*) FROM iam_role_member WHERE member_id = ?")
                        .param(joined.memberId())
                        .query(Integer.class)
                        .single());
        assertThrows(AccessDeniedException.class,
                () -> invitations.accept(operator, issue(false, false)));
    }

    @Test
    void expiryAndDeletedRolesInvalidateUnclaimedInvitations() {
        var expired = issue(false, false);
        jdbc.sql("UPDATE tenant_invitation SET expires_at = 0").update();
        assertThrows(ResourceConflictException.class,
                () -> invitations.accept(operator, expired));

        var deleted = issue(false, false);
        jdbc.sql("DELETE FROM iam_role WHERE id = ?").param(role).update();
        assertThrows(ResourceConflictException.class,
                () -> invitations.accept(operator, deleted));
        assertTrue(new Workspaces(jdbc).list(operator).isEmpty());
    }

    @Test
    void approvalRequiresTheIssuerUntilAnAdministratorTakesOver() {
        var editor = editor();
        var input = new CreateInvitation(Set.of(role), false, true);
        long user = editorUser;
        assertThrows(AccessDeniedException.class, () -> invitations.issue(editor, user, input));
        assertThrows(AccessDeniedException.class,
                () -> invitations.issue(editor,
                        user,
                        new CreateInvitation(Set.of(), true, true)));

        long group = new AccessRepository(jdbc).insert(new AccessRepository.Owner(tenant, true),
                AccessRepository.Kind.GROUP,
                "Editors");
        jdbc.sql("INSERT INTO iam_role_group (role_id, group_id) VALUES (?, ?)")
                .param(role)
                .param(group)
                .update();
        jdbc.sql("INSERT INTO iam_group_member (group_id, member_id) VALUES (?, ?)")
                .param(group)
                .param(editor.memberId())
                .update();
        var token = invitations.issue(editor, user, input).token();
        long id = invitations.preview(operator, token).invitation().id();
        invitations.accept(operator, token);
        assertTrue(new Workspaces(jdbc).list(operator).isEmpty());
        assertThrows(ResourceConflictException.class,
                () -> invitations.accept(operator, token));
        assertThrows(AccessDeniedException.class,
                () -> invitations.decide(scope, teacher, id, true));
        assertTrue(invitations.list(editor, user).items().getFirst().review());

        jdbc.sql("DELETE FROM iam_group_member").update();
        assertThrows(AccessDeniedException.class,
                () -> invitations.decide(editor, user, id, true));
        assertTrue(invitations.list(scope, teacher).items().getFirst().review());
        invitations.decide(scope, teacher, id, true);
        assertEquals(1, new Workspaces(jdbc).list(operator).size());
        assertThrows(ResourceConflictException.class,
                () -> invitations.decide(scope, teacher, id, true));
    }

    @Test
    void restoringRolesAfterAcceptanceDoesNotUndoAnExistingTransfer() {
        var issuer = editor();
        grantReader(issuer);
        var input = new CreateInvitation(Set.of(role), false, true);
        var token = invitations.issue(issuer, editorUser, input).token();
        long id = invitations.preview(operator, token).invitation().id();

        revokeReader(issuer);
        invitations.accept(operator, token);
        grantReader(issuer);

        assertThrows(AccessDeniedException.class,
                () -> invitations.decide(issuer, editorUser, id, true));
        invitations.decide(scope, teacher, id, true);
    }

    @Test
    void restoringRolesWhilePendingReturnsReviewToTheIssuer() {
        var issuer = editor();
        grantReader(issuer);
        var input = new CreateInvitation(Set.of(role), false, true);
        var token = invitations.issue(issuer, editorUser, input).token();
        long id = invitations.preview(operator, token).invitation().id();
        invitations.accept(operator, token);

        revokeReader(issuer);
        assertTrue(invitations.list(scope, teacher).items().getFirst().review());
        grantReader(issuer);

        assertThrows(AccessDeniedException.class,
                () -> invitations.decide(scope, teacher, id, true));
        invitations.decide(issuer, editorUser, id, true);
    }

    @Test
    void rejectionDoesNotReleaseTheLink() {
        var token = issue(false, true);
        long id = invitations.preview(operator, token).invitation().id();
        invitations.accept(operator, token);
        invitations.decide(scope, teacher, id, false);

        assertThrows(ResourceConflictException.class,
                () -> invitations.accept(operator, token));
        assertTrue(new Workspaces(jdbc).list(operator).isEmpty());
    }

    @Test
    void immediateGrantSurvivesIssuerSuspension() {
        var token = issue(false, false);
        jdbc.sql("UPDATE tenant_member SET enabled = FALSE WHERE id = ?")
                .param(scope.memberId())
                .update();
        invitations.accept(operator, token);

        assertEquals(1, new Workspaces(jdbc).list(operator).size());
    }

    private String issue(boolean administrator, boolean approval) {
        var input = new CreateInvitation(Set.of(role), administrator, approval);
        return invitations.issue(scope, teacher, input).token();
    }

    private Workspaces.Scope editor() {
        service.create(scope, teacher, new CreateAccount("editor", "business-test"));
        editorUser = jdbc.sql("SELECT id FROM iam_user WHERE username = 'editor'")
                .query(Long.class)
                .single();
        return new Workspaces(jdbc).requireScope(editorUser, tenant);
    }

    private void grantReader(Workspaces.Scope issuer) {
        jdbc.sql("INSERT INTO iam_role_member (role_id, member_id) VALUES (?, ?)")
                .param(role)
                .param(issuer.memberId())
                .update();
    }

    private void revokeReader(Workspaces.Scope issuer) {
        jdbc.sql("DELETE FROM iam_role_member WHERE role_id = ? AND member_id = ?")
                .param(role)
                .param(issuer.memberId())
                .update();
    }
}
