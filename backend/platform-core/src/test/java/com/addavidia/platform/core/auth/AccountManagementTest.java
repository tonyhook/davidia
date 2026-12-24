package com.addavidia.platform.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

class AccountManagementTest {
    private final BusinessFixtures db = new BusinessFixtures();
    private final UserRepository users = new UserRepository(db.jdbc);
    private final TenantRepository tenants = new TenantRepository(db.jdbc);
    private final Pbkdf2PasswordEncoder encoder = Pbkdf2PasswordEncoder
            .defaultsForSpringSecurity_v5_8();
    private final AccountProvisioner provisioner = new AccountProvisioner(
            users,
            tenants,
            encoder);
    private final AccountDirectoryRepository directory = new AccountDirectoryRepository(
            db.jdbc);
    private final NamespaceRepository namespaces = new NamespaceRepository(db.jdbc);
    private final PasswordService passwords = new PasswordService(users, encoder);
    private final AdministratorService administrators = new AdministratorService(
            namespaces,
            directory,
            provisioner,
            passwords);
    private final AccountManagementService service = new AccountManagementService(
            namespaces,
            directory,
            provisioner,
            users,
            tenants,
            passwords);

    private final TenantMemberService members = new TenantMemberService(
            namespaces,
            directory,
            provisioner,
            tenants,
            passwords);

    @EnableMethodSecurity
    static class Security {
    }

    @Test
    void coreAndBusinessAdministratorsCannotUseEachOthersAccountRoutes() {
        try (var context = new AnnotationConfigApplicationContext()) {
            db.register(context);
            context.register(Security.class,
                    CoreAccountController.class,
                    BusinessAccountController.class);
            context.registerBean(AccountManagementService.class, () -> service);
            context.registerBean(AdministratorService.class, () -> administrators);
            context.register(AdministratorController.class);
            context.refresh();

            long coreNamespace = db.jdbc
                    .sql("SELECT id FROM iam_namespace WHERE biz_id IS NULL")
                    .query(Long.class)
                    .single();
            long coreId = users.insertAccount(coreNamespace, "core", "unused", null);
            users.grantRole(coreId, PlatformRole.GLOBAL_ADMIN);
            long ns = db.seedBusiness(1, "alpha", "business-test");
            var parent = context.getBean(AdministratorController.class);
            var core = context.getBean(CoreAccountController.class);
            var business = context.getBean(BusinessAccountController.class);
            db.global();
            var principal = (AccountPrincipal) SecurityContextHolder.getContext()
                    .getAuthentication()
                    .getPrincipal();
            assertEquals("core", core.list(principal).getFirst().username());
            assertThrows(AccessDeniedException.class, () -> business.list(principal, ns));
            assertEquals("admin",
                    parent.listBusinessAdministrators(principal, 1)
                            .owned()
                            .getFirst()
                            .username());
            assertThrows(AccessDeniedException.class,
                    () -> parent.listTenantAdministrators(principal, 1));

            var auth = db.login("alpha.localhost");
            SecurityContextHolder.getContext().setAuthentication(auth);
            var admin = (AccountPrincipal) auth.getPrincipal();
            assertEquals("admin", business.list(admin, ns).getFirst().username());
            assertThrows(AccessDeniedException.class, () -> core.list(admin));
            assertThrows(AccessDeniedException.class,
                    () -> parent.listBusinessAdministrators(admin, 1));
            assertThrows(ResourceNotFoundException.class,
                    () -> business.list(admin, coreNamespace));

            service.create(admin, ns, new ManagedAccount.Create("helper", "helper-password"));
            var helper = db.login("alpha.localhost", "helper", "helper-password");
            SecurityContextHolder.getContext().setAuthentication(helper);
            var peer = (AccountPrincipal) helper.getPrincipal();
            assertThrows(AccessDeniedException.class, () -> business.list(peer, ns));
            assertThrows(AccessDeniedException.class,
                    () -> business.update(peer,
                            ns,
                            peer.userId(),
                            new ManagedAccount.Change(
                                    ManagedAccount.Attribute.ADMINISTRATOR,
                                    true)));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void administratorsArePeersAndAccountOwnershipIsSeparateFromMembership() {
        db.installTenantAuthorization();
        long ns = db.seedBusiness(1, "alpha", "business-test");
        var admin = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        var grant = new ManagedAccount.Change(ManagedAccount.Attribute.ADMINISTRATOR, true);
        var revoke = new ManagedAccount.Change(ManagedAccount.Attribute.ADMINISTRATOR, false);
        var disable = new ManagedAccount.Change(ManagedAccount.Attribute.ENABLED, false);
        assertThrows(ResourceConflictException.class,
                () -> service.update(admin, ns, admin.userId(), revoke));
        var helper = service
                .create(admin, ns, new ManagedAccount.Create("helper", "helper-password"));
        assertFalse(helper.administrator());
        var peer = (AccountPrincipal) db.login("alpha.localhost", "helper", "helper-password")
                .getPrincipal();
        service.update(admin, ns, helper.id(), grant);
        service.update(peer, ns, admin.userId(), revoke);
        assertThrows(ResourceConflictException.class,
                () -> service.update(admin, ns, peer.userId(), revoke));
        long tenant = tenants.insert(ns, "Team");
        tenants.grantRole(tenants.insertMember(ns, tenant, peer.userId()),
                TenantPlatformRole.TENANT_ADMIN);
        var local = members
                .create(peer, tenant, new ManagedAccount.Create("local", "local-password"));
        assertFalse(local.external());
        assertThrows(ResourceNotFoundException.class,
                () -> service.update(peer, ns, local.id(), grant));
        assertThrows(ResourceConflictException.class,
                () -> members.update(peer, tenant, helper.id(), revoke));
        members.update(peer, tenant, local.id(), grant);
        var owner = (AccountPrincipal) db.login("alpha.localhost", "local", "local-password")
                .getPrincipal();
        assertThrows(AccessDeniedException.class,
                () -> members.update(owner, tenant, helper.id(), disable));
        assertThrows(AccessDeniedException.class,
                () -> members.reset(owner, tenant, helper.id(), "replacement-password"));
        members.update(owner, tenant, helper.id(), revoke);
        assertThrows(ResourceConflictException.class,
                () -> members.update(peer, tenant, local.id(), revoke));
        assertThrows(ResourceConflictException.class,
                () -> members.update(owner, tenant, local.id(), disable));
    }

    @Test
    void concurrentSelfRevocationLeavesOneAdministrator() throws Exception {
        long ns = db.seedBusiness(1, "alpha", "business-test");
        var admin = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        var second = service
                .create(admin, ns, new ManagedAccount.Create("second", "second-password"));
        service.update(admin,
                ns,
                second.id(),
                new ManagedAccount.Change(ManagedAccount.Attribute.ADMINISTRATOR, true));
        var peer = (AccountPrincipal) db.login("alpha.localhost", "second", "second-password")
                .getPrincipal();
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var attempts = Stream.of(admin, peer).map(actor -> pool.submit(() -> {
                var tx = new TransactionTemplate(
                        new JdbcTransactionManager(db.jdbcDataSource()));
                tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
                barrier.await(5, TimeUnit.SECONDS);
                try {
                    tx.executeWithoutResult(status -> service.update(actor,
                            ns,
                            actor.userId(),
                            new ManagedAccount.Change(
                                    ManagedAccount.Attribute.ADMINISTRATOR,
                                    false)));
                    return true;
                } catch (ResourceConflictException expected) {
                    return false;
                }
            })).toList();
            assertNotEquals(attempts.getFirst().get(), attempts.getLast().get());
        }
        assertEquals(1,
                db.jdbc.sql("SELECT COUNT(*) FROM platform_role_grant")
                        .query(Integer.class)
                        .single());
    }

    @Test
    void parentCanOnlyFillVacanciesAndResetOwnedAdministrators() {
        db.installTenantAuthorization();
        long ns = db.seedBusiness(1, "alpha", "business-test");
        var admin = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        long tenant = tenants.insert(ns, "Team");
        var helper = service
                .create(admin, ns, new ManagedAccount.Create("helper", "helper-password"));
        provisioner.createTenantAdmin(ns, tenant, null, null, helper.id());
        var replacement = new AdministratorService.Appointment(null, "owner", "owner-password");
        assertThrows(ResourceConflictException.class,
                () -> administrators.appoint(admin, tenant, replacement));
        assertThrows(ResourceNotFoundException.class,
                () -> administrators
                        .reset(admin, true, tenant, helper.id(), "changed-password"));
        service.update(admin,
                ns,
                helper.id(),
                new ManagedAccount.Change(ManagedAccount.Attribute.ENABLED, false));
        administrators.appoint(admin, tenant, replacement);
        long owner = administrators.list(admin, true, tenant).owned().getFirst().id();
        administrators.reset(admin, true, tenant, owner, "replacement-password");
        db.login("alpha.localhost", "owner", "replacement-password");
        assertThrows(AccessDeniedException.class, () -> administrators.list(admin, false, 1));
        assertThrows(InvalidInputException.class,
                () -> provisioner
                        .createTenantAdmin(ns, tenants.insert(ns, "Other"), null, null, owner));
    }

    @Test
    void appointingAnAdministratorWithAnExistingUsernameReturnsConflict() throws Exception {
        db.installTenantAuthorization();
        long namespace = db.seedBusiness(1, "alpha", "business-test");
        long tenant = tenants.insert(namespace, "Team");
        var actor = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        var api = new AdministratorController(administrators);
        var input = new AdministratorService.Appointment(null, "admin", "replacement-password");

        var duplicate = assertThrows(DuplicateKeyException.class,
                () -> api.appoint(actor, tenant, input));
        var handlers = new ExceptionHandlerMethodResolver(AdministratorController.class);
        assertEquals(AdministratorController.class.getDeclaredMethod("duplicate"),
                handlers.resolveMethod(duplicate));
        var problem = api.duplicate();
        assertEquals(HttpStatus.CONFLICT.value(), problem.getStatus());
        assertEquals("duplicateUsername", problem.getProperties().get("code"));
    }

    @Test
    void invitationRequiresAnEligibleAccountAndIsSingleUse() {
        db.installTenantAuthorization();
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V8__tenant_invitation.sql"))
                .execute(db.jdbcDataSource());
        long ns = db.seedBusiness(1, "alpha", "business-test");
        var admin = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        long tenant = tenants.insert(ns, "Team");
        tenants.appoint(ns, tenant, admin.userId());
        var invitations = new InvitationService(
                namespaces,
                directory,
                new InvitationRepository(db.jdbc),
                tenants);
        var invite = invitations.issue(admin, tenant);
        assertThrows(ResourceNotFoundException.class, () -> invitations.accept(admin, invite));
        service.create(admin, ns, new ManagedAccount.Create("helper", "helper-password"));
        var helper = (AccountPrincipal) db.login("alpha.localhost", "helper", "helper-password")
                .getPrincipal();
        assertEquals(tenant, invitations.accept(helper, invite));
        assertFalse(members.list(admin, tenant).getLast().administrator());
        service.create(admin, ns, new ManagedAccount.Create("other", "another-password"));
        var other = (AccountPrincipal) db.login("alpha.localhost", "other", "another-password")
                .getPrincipal();
        assertThrows(ResourceNotFoundException.class, () -> invitations.accept(other, invite));
        var expired = invitations.issue(admin, tenant);
        db.jdbc.sql("UPDATE tenant_invitation SET expires_at=0").update();
        assertThrows(ResourceNotFoundException.class, () -> invitations.accept(other, expired));
    }

    @Test
    void businessManagesSecondaryAccountsWithoutGrantingEntryAdministration() {
        db.seedBusiness(1, "alpha", "business-test");
        long other = db.seedBusiness(2, "beta", "business-test");
        long secondary = db.addEntry(1, "second.localhost");
        var admin = (AccountPrincipal) db.login("alpha.localhost").getPrincipal();
        var helper = service.create(admin,
                secondary,
                new ManagedAccount.Create("helper", "helper-password"));
        assertEquals(helper, service.list(admin, secondary).getFirst());
        assertThrows(ResourceNotFoundException.class, () -> service.list(admin, other));
        assertThrows(AccessDeniedException.class,
                () -> service.update(admin,
                        secondary,
                        helper.id(),
                        new ManagedAccount.Change(
                                ManagedAccount.Attribute.ADMINISTRATOR,
                                true)));
        db.login("second.localhost", "helper", "helper-password");
    }
}
