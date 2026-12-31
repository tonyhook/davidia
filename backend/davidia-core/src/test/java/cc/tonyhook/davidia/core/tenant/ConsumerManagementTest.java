package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import cc.tonyhook.davidia.core.auth.BusinessFixtures;
import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.Grants;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.IdentityScope;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.Subject;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import cc.tonyhook.davidia.core.tenant.ConsumerManagement.Edit;
import cc.tonyhook.davidia.core.tenant.ConsumerManagement.State;
import cc.tonyhook.davidia.core.tenant.ConsumerRepository.Kind;
import cc.tonyhook.davidia.core.tenant.TenantPackages.EditPackage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class ConsumerManagementTest {
    private static final String READ = "alpha:consumer:record:read";
    private static final Set<String> KEYS = Set.of(READ);
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private ConsumerManagement consumers;
    private ConsumerDirectories directories;
    private TenantPackages packages;
    private long school;
    private long other;
    private long plan;
    private Actor admin;
    private Actor member;

    @BeforeEach
    void setup() {
        var accounts = new BusinessFixtures();
        var read = new Permission(Permission.Scope.CONSUMER, "record:read", "Read", "查看");
        var plugin = new Plugin(new PluginDescriptor("alpha", "Alpha", "1"), List.of(read));
        accounts.register(context);
        context.registerBean(PluginRegistry.class, () -> new PluginRegistry(List.of(plugin)));
        context.register(TenantManagementTest.Security.class,
                TenantRepository.class,
                MemberRepository.class,
                TenantPackages.class,
                BusinessAccounts.class,
                Workspaces.class,
                AccessRepository.class,
                AccessManagement.class,
                ConsumerDirectories.class,
                ConsumerRepository.class,
                ConsumerManagement.class);
        context.refresh();

        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/core/V13__consumer_access.sql"))
                .execute(context.getBean(JdbcTransactionManager.class).getDataSource());
        consumers = context.getBean(ConsumerManagement.class);
        directories = context.getBean(ConsumerDirectories.class);
        packages = context.getBean(TenantPackages.class);

        var tenants = context.getBean(TenantRepository.class);
        long ns = accounts.seedBusiness(1, "alpha", "business-test");
        school = tenants.insert(ns, "School");
        other = tenants.insert(ns, "Other");
        long user = tenants.candidates(1, ns).getFirst().id();
        tenants.grantRole(tenants.insertMember(ns, school, user),
                TenantPlatformRole.TENANT_ADMIN);
        tenants.insertMember(ns, other, user);

        var workspaces = context.getBean(Workspaces.class);
        admin = new Actor(1, user, workspaces.requireScope(user, school));
        member = new Actor(1, user, workspaces.requireScope(user, other));
        plan = packages.create(1, new EditPackage("School", KEYS, Set.of(school), null)).id();
        directories.register("alpha", IdentityScope.TENANT, new Profiles(school));
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void editKindsUseThePublicLowercaseNames() {
        var json = new JsonMapper();
        assertEquals(Kind.SUBJECT, json.readValue("\"subject\"", Kind.class));
        assertEquals(Kind.ROLE, json.readValue("\"role\"", Kind.class));
        assertEquals(Kind.GROUP, json.readValue("\"group\"", Kind.class));
    }

    @Test
    void onlyAdministratorsCanListAndManageTheirOwnDirectory() {
        var query = new ConsumerProfiles.Query(" Alice ", 0, 10, "number", false);
        assertEquals("Alice", consumers.profiles(admin, query).items().getFirst().display());
        assertThrows(AccessDeniedException.class, () -> consumers.profiles(member, query));
        assertThrows(AccessDeniedException.class, () -> consumers.read(member, "A"));
        assertThrows(AccessDeniedException.class, () -> consumers.save(member, role(0L)));
        assertThrows(InvalidInputException.class, () -> consumers.read(admin, "a"));
        assertThrows(InvalidInputException.class,
                () -> consumers.profiles(admin,
                        new ConsumerProfiles.Query("", 0, 20, "unknown", false)));
        assertNull(consumers.read(admin, null).user());
    }

    @Test
    void directRoleAndGroupGrantsRemainBoundToTheTenantPackage() {
        var state = granted();
        assertEquals(4, state.user().effective().get(READ).size());
        assertEquals(new Grants(true, KEYS), consumers.resolve(1, school, "alpha", "A"));
        assertEquals(new Grants(true, Set.of()), consumers.resolve(1, school, "alpha", "a"));
        assertTrue(consumers.resolve(1, other, "alpha", "A").permissions().isEmpty());
        assertThrows(StaleVersionException.class, () -> consumers.save(admin, role(0L)));

        long group = state.groups().keySet().iterator().next();
        consumers.save(admin, group(state, group, "Renamed"));
        assertEquals(Set.of(group), consumers.read(admin, "A").user().groups());

        packages.update(1, plan, new EditPackage("School", KEYS, Set.of(), 0L));
        assertTrue(consumers.resolve(1, school, "alpha", "A").permissions().isEmpty());
        assertTrue(consumers.read(admin, "A").user().effective().isEmpty());
    }

    @Test
    void crossTenantRolesCannotBeAssignedByAnAdministratorOfBothTenants() {
        var state = granted();
        var tenants = context.getBean(TenantRepository.class);
        tenants.grantRole(member.active().memberId(), TenantPlatformRole.TENANT_ADMIN);
        var otherAdmin = new Actor(
                1,
                member.userId(),
                context.getBean(Workspaces.class).requireScope(member.userId(), other));
        var foreign = new Edit(
                0L,
                Kind.GROUP,
                null,
                null,
                "Other",
                Set.of(),
                state.roles().keySet(),
                Set.of(),
                false);
        assertThrows(InvalidInputException.class, () -> consumers.save(otherAdmin, foreign));
        assertTrue(consumers.read(otherAdmin, null).groups().isEmpty());
        assertThrows(InvalidInputException.class, () -> consumers.read(otherAdmin, "A"));
    }

    @Test
    void suspensionPreservesRelationsAndRetirementOnlyClearsTheSubject() {
        var before = granted();
        assertThrows(InvalidInputException.class,
                () -> consumers.setEnabled(school, "beta", "A", false));
        assertThrows(InvalidInputException.class, () -> consumers.retire(school, "beta", "A"));

        consumers.setEnabled(school, "alpha", "A", false);
        var paused = consumers.read(admin, "A");
        assertTrue(paused.user().userEnabled());
        assertFalse(paused.user().grantsActive());
        assertTrue(paused.user().effective().isEmpty());
        assertFalse(consumers.resolve(1, school, "alpha", "A").active());

        consumers.setEnabled(school, "alpha", "A", false);
        assertEquals(paused.revision(), consumers.read(admin, null).revision());

        consumers.setEnabled(school, "alpha", "A", true);
        assertEquals(before.user().effective(), consumers.read(admin, "A").user().effective());

        consumers.retire(school, "alpha", "A");
        var after = consumers.read(admin, "A");
        assertTrue(after.revision() > before.revision());
        assertEquals(0, after.user().id());
        assertEquals(before.roles().keySet(), after.roles().keySet());
        assertEquals(before.groups().keySet(), after.groups().keySet());

        consumers.retire(school, "alpha", "A");
        assertEquals(after.revision(), consumers.read(admin, null).revision());
    }

    @Test
    void aDisabledDirectoryUserDoesNotImplySuspendedTenantGrants() {
        var user = consumers.read(admin, "B").user();
        assertFalse(user.userEnabled());
        assertTrue(user.grantsActive());
        assertTrue(user.effective().isEmpty());

        var json = new JsonMapper().valueToTree(user);
        assertFalse(json.required("userEnabled").booleanValue());
        assertTrue(json.required("grantsActive").booleanValue());
    }

    @Test
    void suspensionBeforeAnyGrantIsRecordedWithoutAnAdministrator() {
        consumers.setEnabled(school, "alpha", "A", false);
        assertFalse(consumers.resolve(1, school, "alpha", "A").active());

        consumers.setEnabled(school, "alpha", "A", true);
        assertEquals(new Grants(true, Set.of()), consumers.resolve(1, school, "alpha", "A"));
    }

    @Test
    void aFailedAuditWriteRollsBackTheRoleAndItsGrants() {
        context.getBean(JdbcClient.class)
                .sql("ALTER TABLE consumer_change ADD CONSTRAINT reject_actor CHECK (actor_id IS NULL)")
                .update();

        assertThrows(DataIntegrityViolationException.class,
                () -> consumers.save(admin, role(0L)));
        var state = consumers.read(admin, null);
        assertEquals(0, state.revision());
        assertTrue(state.roles().isEmpty());
    }

    private State granted() {
        consumers.save(admin, role(0L));
        var roles = consumers.read(admin, null);
        consumers.save(admin, group(roles, null, "Group"));

        var groups = consumers.read(admin, "A");
        consumers.save(admin,
                new Edit(
                        groups.revision(),
                        Kind.SUBJECT,
                        null,
                        "A",
                        null,
                        KEYS,
                        groups.roles().keySet(),
                        groups.groups().keySet(),
                        false));
        return consumers.read(admin, "A");
    }

    private Edit role(long revision) {
        return new Edit(
                revision,
                Kind.ROLE,
                null,
                null,
                "Role",
                KEYS,
                Set.of(),
                Set.of(),
                false);
    }

    private Edit group(State state, Long id, String name) {
        return new Edit(
                state.revision(),
                Kind.GROUP,
                id,
                null,
                name,
                KEYS,
                state.roles().keySet(),
                Set.of(),
                false);
    }

    private record Plugin(PluginDescriptor descriptor,
            List<Permission> permissions) implements BusinessPlugin {
    }

    private record Profiles(long school) implements ConsumerProfiles {
        @Override
        public Optional<Subject> subject(long tenantId, String key) {
            if (tenantId == school && key.equals("B")) {
                return Optional.of(new Subject(key, "Bob", false));
            }

            return tenantId == school && key.equals("A")
                    ? Optional.of(new Subject(key, "Alice", true))
                    : Optional.empty();
        }

        @Override
        public List<Field> fields() {
            return List.of(new Field("number", "编号", "Number"));
        }

        @Override
        public Page search(long tenantId, Query query) {
            assertEquals(school, tenantId);
            assertEquals("Alice", query.search());
            return new Page(List.of(new Profile("A", "Alice", true, Map.of("number", "1"))), 1);
        }
    }
}
