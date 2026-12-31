package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import cc.tonyhook.davidia.core.error.InvalidInputException;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.Grants;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.IdentityScope;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles.Query;
import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.tenant.AccessManagement.Actor;
import cc.tonyhook.davidia.core.tenant.ConsumerDirectories.Binding;
import cc.tonyhook.davidia.core.tenant.ConsumerRepository.Kind;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ConsumerManagement {
    record Profiles(List<ConsumerProfiles.Field> fields, List<ConsumerProfiles.Profile> items,
            long total) {
    }

    record State(long revision, Map<String, Permission> permissions, ConsumerNode user,
            Map<Long, ConsumerNode> roles, Map<Long, ConsumerNode> groups) {
    }

    record Edit(Long revision, Kind kind, Long id, String key, String name,
            Set<String> permissions, Set<Long> roles, Set<Long> groups, boolean remove) {
        String detail() {
            if (kind != Kind.SUBJECT) {
                return toString();
            }
            return "key=" + key + ", roles=" + roles + ", groups=" + groups + ", permissions="
                    + permissions;
        }
    }

    private final AccessManagement access;
    private final ConsumerDirectories directories;
    private final TenantPackages packages;
    private final ConsumerRepository consumers;

    ConsumerManagement(
            AccessManagement access,
            ConsumerDirectories directories,
            TenantPackages packages,
            ConsumerRepository consumers) {
        this.access = access;
        this.directories = directories;
        this.packages = packages;
        this.consumers = consumers;
    }

    @Transactional(readOnly = true)
    public Profiles profiles(Actor actor, Query query) {
        var binding = directory(actor, false);
        if (!(binding.directory() instanceof ConsumerProfiles profiles)) {
            throw new AccessDeniedException("No profile directory");
        }

        require(query.page() >= 0 && query.size() > 0 && query.size() <= 100);
        require(query.search().length() <= 255);
        require(List.of("key", "display", "enabled").contains(query.sort())
                || binding.fields().stream().anyMatch(f -> f.key().equals(query.sort())));

        var result = profiles.search(actor.active().tenantId(),
                new Query(
                        query.search().strip(),
                        query.page(),
                        query.size(),
                        query.sort(),
                        query.descending()));
        return new Profiles(binding.fields(), result.items(), result.total());
    }

    @Transactional(readOnly = true)
    public State read(Actor actor, String key) {
        var binding = directory(actor, false);
        long revision = consumers.revision(actor.active().tenantId());
        var state = state(actor, binding, key, revision);

        if (state.user() != null) {
            state.user()
                    .collectSources(state.permissions().keySet(),
                            state.roles(),
                            state.groups());
        }

        return state;
    }

    @Transactional
    public void save(Actor actor, Edit edit) {
        var binding = directory(actor, true);
        long tenantId = actor.active().tenantId();

        require(edit.kind() != null && edit.revision() != null);
        if (consumers.revision(tenantId) != edit.revision()) {
            throw new StaleVersionException();
        }

        try {
            if (edit.remove()) {
                require(edit.kind() != Kind.SUBJECT && edit.id() != null);
                require(consumers.delete(tenantId, edit.kind(), edit.id()));
            } else {
                String key = edit.kind() == Kind.SUBJECT ? edit.key() : null;
                var state = state(actor, binding, key, edit.revision());
                update(tenantId, binding.scope(), state, edit);
            }

            String operation = (edit.remove() ? "delete " : "save ") + edit.kind().suffix;
            consumers.recordChange(tenantId, actor.userId(), operation, edit.detail());
        } catch (DuplicateKeyException e) {
            throw new ResourceConflictException();
        }
    }

    private void update(long tenantId, IdentityScope scope, State state, Edit edit) {
        require(edit.permissions() != null && edit.roles() != null && edit.groups() != null);
        require(state.roles().keySet().containsAll(edit.roles()));
        require(state.groups().keySet().containsAll(edit.groups()));
        require(edit.kind() == Kind.SUBJECT || edit.groups().isEmpty());
        require(edit.kind() != Kind.ROLE || edit.roles().isEmpty());

        var old = switch (edit.kind()) {
            case SUBJECT -> state.user();
            case ROLE -> state.roles().get(edit.id());
            case GROUP -> state.groups().get(edit.id());
        };

        for (String permission : edit.permissions()) {
            require(state.permissions().containsKey(permission)
                    || old != null && old.permissions().contains(permission));
        }

        long id;
        if (edit.kind() == Kind.SUBJECT) {
            require(old != null && old.key().equals(edit.key()));
            id = old.id() == 0
                    ? consumers.insertSubject(tenantId, scope, old.key(), true)
                    : old.id();
            consumers.replaceGroups(tenantId, id, edit.groups());
        } else {
            id = saveNamed(tenantId, old, edit);
        }

        if (edit.kind() != Kind.ROLE) {
            consumers.replaceRoles(tenantId, edit.kind(), id, edit.roles());
        }
        consumers.replacePermissions(tenantId, edit.kind(), id, edit.permissions());
    }

    private long saveNamed(long tenantId, ConsumerNode old, Edit edit) {
        require(edit.name() != null && !edit.name().isBlank()
                && edit.name().strip().length() <= 128);
        String name = edit.name().strip();
        if (edit.id() == null) {
            return consumers.insertNamed(tenantId, edit.kind(), name);
        }

        require(old != null);
        consumers.rename(tenantId, edit.kind(), old.id(), name);
        return old.id();
    }

    private Binding directory(Actor actor, boolean lock) {
        access.requireAdministrator(actor, lock);
        return directories.require(access.activePlugin(actor));
    }

    private State state(Actor actor, Binding binding, String key, long revision) {
        long tenantId = actor.active().tenantId();
        var allowed = packages.availableForConsumers(actor.bizId(), tenantId);
        var roles = consumers.roles(tenantId);
        var groups = consumers.groups(tenantId);
        var user = key == null ? null : user(tenantId, binding, key);
        return new State(revision, allowed, user, roles, groups);
    }

    private ConsumerNode user(long tenantId, Binding binding, String key) {
        requireKey(key);
        var profile = binding.directory()
                .subject(tenantId, key)
                .filter(person -> key.equals(person.key()))
                .orElseThrow(InvalidInputException::new);

        var subject = consumers.subject(tenantId, binding.scope(), key);
        if (subject.isEmpty()) {
            return new ConsumerNode(0, key, profile.display(), profile.enabled(), true);
        }

        var stored = subject.get();
        var user = new ConsumerNode(
                stored.id(),
                key,
                profile.display(),
                profile.enabled(),
                stored.enabled());
        consumers.loadGrants(tenantId, user);
        return user;
    }

    @Transactional
    public void setEnabled(long tenantId, String slug, String key, boolean enabled) {
        var scope = lockTenant(tenantId, slug, key);
        var previous = consumers.subject(tenantId, scope, key);
        if (previous.map(ConsumerRepository.StoredSubject::enabled).orElse(true) == enabled) {
            return;
        }

        if (previous.isEmpty()) {
            consumers.insertSubject(tenantId, scope, key, false);
        } else {
            consumers.setEnabled(tenantId, previous.get().id(), enabled);
        }

        consumers.recordChange(tenantId,
                null,
                enabled ? "resume subject" : "suspend subject",
                "key=" + key);
    }

    @Transactional
    public void retire(long tenantId, String slug, String key) {
        var scope = lockTenant(tenantId, slug, key);
        if (consumers.retire(tenantId, scope, key)) {
            consumers.recordChange(tenantId, null, "retire subject", "key=" + key);
        }
    }

    private IdentityScope lockTenant(long tenantId, String slug, String key) {
        requireKey(key);

        // Background retries have no HTTP session. Bind the tenant to the calling plugin.
        require(consumers.lockTenant(tenantId, slug));
        return directories.require(slug).scope();
    }

    @Transactional(readOnly = true)
    public Grants resolve(long bizId, long tenantId, String slug, String key) {
        requireKey(key);
        var subject = consumers.subject(tenantId, directories.require(slug).scope(), key);
        if (subject.isEmpty()) {
            // The plugin may grant review scopes independently of Core permissions.
            return new Grants(true, Set.of());
        }
        if (!subject.get().enabled()) {
            return new Grants(false, Set.of());
        }

        var granted = consumers.grantedPermissions(tenantId, subject.get().id());
        var allowed = packages.availableForConsumers(bizId, tenantId);
        return new Grants(
                true,
                granted.stream()
                        .filter(allowed::containsKey)
                        .collect(Collectors.toUnmodifiableSet()));
    }

    private void requireKey(String key) {
        require(key != null && key.matches("[!-~]{1,128}"));
    }
}
