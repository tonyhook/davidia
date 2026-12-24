package com.addavidia.platform.core.auth;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.addavidia.platform.core.auth.GrantRepository.Definition;
import com.addavidia.platform.core.auth.GrantRepository.Scope;
import com.addavidia.platform.core.auth.GrantRepository.Target;
import com.addavidia.platform.core.biz.BusinessPluginRepository;
import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.plugin.PluginRegistry;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class GrantService {
    private final NamespaceRepository namespaces;
    private final AccountDirectoryRepository directory;
    private final GrantRepository grants;
    private final BusinessPluginRepository bindings;
    private final PluginRegistry plugins;

    GrantService(
            NamespaceRepository namespaces,
            AccountDirectoryRepository directory,
            GrantRepository grants,
            BusinessPluginRepository bindings,
            PluginRegistry plugins) {
        this.namespaces = namespaces;
        this.directory = directory;
        this.grants = grants;
        this.bindings = bindings;
        this.plugins = plugins;
    }

    record Permission(String key, String plugin, String en, String zh, boolean available) {
    }

    record Catalog(List<Permission> permissions, List<Target> targets,
            List<Definition> definitions) {
    }

    record Edit(String name, Set<String> permissions, Set<Long> targets, Long version) {
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Catalog list(long bizId, Long tenantId) {
        return catalog(new Scope(bizId, tenantId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long save(AccountPrincipal actor, Long tenantId, Long id, Edit edit) {
        if (actor.bizId() == null) {
            throw new AccessDeniedException("Business account required");
        }
        long home = directory.findNamespace(actor.userId())
                .orElseThrow(ResourceNotFoundException::new);
        if (tenantId != null) {
            long primary = namespaces.findPrimary(actor.bizId())
                    .orElseThrow(ResourceNotFoundException::new);
            if (primary != home) {
                namespaces.lock(primary);
            }
        }
        namespaces.lock(home);
        var scope = new Scope(actor.bizId(), tenantId);
        if (edit.name() == null || edit.name().isBlank() || edit.name().length() > 128
                || edit.permissions() == null || edit.targets() == null
                || (id != null && edit.version() == null)) {
            throw new InvalidInputException();
        }
        var catalog = catalog(scope);
        var previous = id == null
                ? new Definition(0, "", 0, Set.of(), Set.of())
                : catalog.definitions()
                        .stream()
                        .filter(d -> d.id() == id)
                        .findFirst()
                        .orElseThrow(ResourceNotFoundException::new);
        if (id != null && previous.version() != edit.version()) {
            throw new StaleVersionException();
        }
        var permissions = new HashSet<>(previous.permissions());
        catalog.permissions()
                .stream()
                .filter(Permission::available)
                .map(Permission::key)
                .forEach(permissions::add);
        var targets = new HashSet<>(previous.targets());
        catalog.targets()
                .stream()
                .filter(Target::enabled)
                .map(Target::id)
                .forEach(targets::add);
        if (!permissions.containsAll(edit.permissions())
                || !targets.containsAll(edit.targets())) {
            throw new InvalidInputException();
        }
        return grants.save(scope,
                id,
                edit.name().strip(),
                previous.version(),
                edit.permissions(),
                edit.targets());
    }

    private Catalog catalog(Scope scope) {
        var enabled = bindings.enabledSlugs(scope.bizId());
        Set<String> allowed = scope.role() ? grants.entitlements(scope) : Set.of();
        var definitions = grants.definitions(scope);
        var keys = new TreeSet<String>();
        definitions.forEach(d -> keys.addAll(d.permissions()));
        var available = new HashSet<String>();
        for (String key : plugins.catalog().keySet()) {
            if (enabled.contains(plugins.permissionOwner(key).orElseThrow())
                    && (!scope.role() || allowed.contains(key))) {
                available.add(key);
                keys.add(key);
            }
        }
        var permissions = new ArrayList<Permission>();
        for (String key : keys) {
            var resource = plugins.catalog().get(key);
            if (resource == null) {
                permissions.add(new Permission(key, "", key, key, false));
            } else {
                var plugin = plugins.installed()
                        .get(plugins.permissionOwner(key).orElseThrow());
                permissions.add(new Permission(
                        key,
                        plugin.name(),
                        resource.en(),
                        resource.zh(),
                        available.contains(key)));
            }
        }
        return new Catalog(permissions, grants.targets(scope), definitions);
    }
}
