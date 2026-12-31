package cc.tonyhook.davidia.core.tenant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

record ConsumerNode(long id, String key, String name, boolean userEnabled, boolean grantsActive,
        Set<String> permissions, Set<Long> roles, Set<Long> groups,
        Map<String, List<List<String>>> effective) {
    ConsumerNode(long id, String key, String name, boolean userEnabled, boolean grantsActive) {
        this(id, key, name, userEnabled, grantsActive, new LinkedHashSet<>(),
                new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashMap<>());
    }

    void collectSources(
            Set<String> allowed,
            Map<Long, ConsumerNode> rolesById,
            Map<Long, ConsumerNode> groupsById) {
        if (!userEnabled || !grantsActive) {
            return;
        }

        include(this, allowed);
        for (long roleId : roles) {
            var role = rolesById.get(roleId);
            include(role, allowed, "role", role.name());
        }

        for (long groupId : groups) {
            var group = groupsById.get(groupId);
            include(group, allowed, "group", group.name());
            for (long roleId : group.roles()) {
                var role = rolesById.get(roleId);
                include(role, allowed, "group", group.name(), role.name());
            }
        }
    }

    private void include(ConsumerNode source, Set<String> allowed, String... path) {
        for (String permission : source.permissions()) {
            if (allowed.contains(permission)) {
                effective.computeIfAbsent(permission, ignored -> new ArrayList<>())
                        .add(List.of(path));
            }
        }
    }
}
