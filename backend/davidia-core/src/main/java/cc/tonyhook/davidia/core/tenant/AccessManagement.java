package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Entry;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Kind;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Owner;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Target;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccessManagement {
    record Actor(long bizId, long userId, Workspaces.Scope active) {
    }

    record Person(long id, String username, String host, boolean enabled) {
    }

    record Roles(List<Entry<String>> roles, Map<String, Permission> permissions) {
    }

    record Groups(List<Entry<Long>> groups, List<Person> people) {
    }

    record EditRole(String name, Set<String> permissions, Long version) {
    }

    record EditGroup(String name, Set<Long> people, Long version) {
    }

    record Group(long id, String name) {
    }

    record Grants(AccessRepository.Role role, List<Person> people, List<Group> groups,
            Set<Long> directIds, Set<Long> groupIds) {
    }

    record EditGrants(Set<Long> directIds, Set<Long> groupIds, Long version) {
    }

    private final AccessRepository access;
    private final TenantPackages packages;
    private final BusinessAccounts accounts;
    private final MemberRepository members;

    AccessManagement(
            AccessRepository access,
            TenantPackages packages,
            BusinessAccounts accounts,
            MemberRepository members) {
        this.access = access;
        this.packages = packages;
        this.accounts = accounts;
        this.members = members;
    }

    @Transactional(readOnly = true)
    public Roles roles(Actor actor) {
        Owner owner = owner(actor, false);
        return new Roles(access.roles(owner), permissions(actor));
    }

    @Transactional
    public void saveRole(Actor actor, Long id, EditRole input) {
        Owner owner = owner(actor, true);
        long roleId = save(owner, Kind.ROLE, id, input.name(), input.version());
        var current = access.permissions(roleId);
        var available = permissions(actor);

        require(input.permissions() != null);
        for (String key : input.permissions()) {
            require(key != null && (current.contains(key) || available.containsKey(key)));
        }

        access.replacePermissions(roleId, input.permissions());
    }

    @Transactional(readOnly = true)
    public Groups groups(Actor actor) {
        Owner owner = owner(actor, false);
        return new Groups(access.groups(owner), people(owner));
    }

    @Transactional
    public void saveGroup(Actor actor, Long id, EditGroup input) {
        Owner owner = owner(actor, true);
        long groupId = save(owner, Kind.GROUP, id, input.name(), input.version());
        var current = access.people(owner, groupId);
        validatePeople(owner, current, input.people());
        access.replacePeople(owner, groupId, input.people());
    }

    private void validatePeople(Owner owner, Set<Long> current, Set<Long> selected) {
        var eligible = people(owner).stream()
                .filter(person -> person.enabled() || current.contains(person.id()))
                .map(Person::id)
                .collect(Collectors.toSet());

        require(selected != null && eligible.containsAll(selected));
    }

    @Transactional
    public void delete(Actor actor, Kind kind, long id, long version) {
        access.delete(owner(actor, true), kind, id, version);
    }

    @Transactional(readOnly = true)
    public Grants grants(Actor actor, long id) {
        Owner owner = owner(actor, false);
        var role = access.role(owner, id);
        var groups = access.groupNames(owner);

        return new Grants(
                role,
                people(owner),
                groups,
                access.grants(owner.tenant() ? Target.MEMBER : Target.ACCOUNT, id),
                access.grants(Target.GROUP, id));
    }

    @Transactional
    public void assign(Actor actor, long id, EditGrants input) {
        Owner owner = owner(actor, true);
        require(input.version() != null && input.groupIds() != null);

        access.touchRole(owner, id, input.version());
        Target target = owner.tenant() ? Target.MEMBER : Target.ACCOUNT;
        validatePeople(owner, access.grants(target, id), input.directIds());

        var groups = access.groupNames(owner)
                .stream()
                .map(Group::id)
                .collect(Collectors.toSet());
        require(groups.containsAll(input.groupIds()));

        access.replaceGrants(target, id, input.directIds());
        access.replaceGrants(Target.GROUP, id, input.groupIds());
    }

    void requireAdministrator(Actor actor, boolean lock) {
        members.requireAdministrator(actor.active(), actor.userId(), lock);
    }

    String activePlugin(Actor actor) {
        return access.activePlugin(actor)
                .orElseThrow(() -> new AccessDeniedException("Inactive account or workspace"));
    }

    @Transactional(readOnly = true)
    public Map<String, Permission> effective(Actor actor) {
        activePlugin(actor);

        var scope = actor.active();
        var owner = scope == null
                ? new Owner(actor.bizId(), false)
                : new Owner(scope.tenantId(), true);
        long person = scope == null ? actor.userId() : scope.memberId();
        var granted = access.grantedPermissions(owner, person);

        if (granted.isEmpty()) {
            return Map.of();
        }

        var result = new LinkedHashMap<>(permissions(actor));
        result.keySet().retainAll(granted);
        return result;
    }

    private Owner owner(Actor actor, boolean lock) {
        if (actor.active() == null) {
            return new Owner(actor.bizId(), false);
        }

        members.requireAdministrator(actor.active(), actor.userId(), lock);
        return new Owner(actor.active().tenantId(), true);
    }

    private Map<String, Permission> permissions(Actor actor) {
        return actor.active() == null
                ? packages.catalog(actor.bizId(), Permission.Scope.BUSINESS)
                : packages.available(actor.bizId(), actor.active().tenantId());
    }

    private List<Person> people(Owner owner) {
        if (owner.tenant()) {
            return members.members(owner.id())
                    .stream()
                    .map(m -> new Person(m.id(), m.username(), null, m.enabled()))
                    .toList();
        }

        return accounts.list(owner.id())
                .stream()
                .map(a -> new Person(a.id(), a.username(), a.host(), a.enabled()))
                .toList();
    }

    private long save(Owner owner, Kind kind, Long id, String name, Long version) {
        require(name != null && !name.isBlank() && name.strip().length() <= 128);

        if (id == null) {
            return access.insert(owner, kind, name.strip());
        }
        require(version != null);

        access.rename(owner, kind, id, version, name.strip());
        return id;
    }
}
