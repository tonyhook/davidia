package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Entry;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Kind;
import cc.tonyhook.davidia.core.tenant.AccessRepository.Owner;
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
        var eligible = people(owner).stream()
                .filter(person -> person.enabled() || current.contains(person.id()))
                .map(Person::id)
                .collect(Collectors.toSet());

        require(input.people() != null && eligible.containsAll(input.people()));

        access.replacePeople(owner, groupId, input.people());
    }

    @Transactional
    public void delete(Actor actor, Kind kind, long id, long version) {
        access.delete(owner(actor, true), kind, id, version);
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
