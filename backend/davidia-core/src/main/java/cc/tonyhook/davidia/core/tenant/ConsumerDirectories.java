package cc.tonyhook.davidia.core.tenant;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import cc.tonyhook.davidia.core.plugin.ConsumerAccess;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
class ConsumerDirectories {
    record Binding(ConsumerAccess.IdentityScope scope, ConsumerAccess.Directory directory,
            List<ConsumerProfiles.Field> fields) {
        Binding {
            fields = List.copyOf(fields);
            if (fields.stream()
                    .map(ConsumerProfiles.Field::key)
                    .distinct()
                    .count() != fields.size()) {
                throw new IllegalArgumentException("Expected distinct directory fields");
            }
        }

        Binding(ConsumerAccess.IdentityScope scope, ConsumerAccess.Directory directory) {
            this(scope, directory,
                    directory instanceof ConsumerProfiles profiles
                            ? profiles.fields()
                            : List.of());
        }
    }

    private final Map<String, Binding> bindings = new ConcurrentHashMap<>();

    void register(
            String slug,
            ConsumerAccess.IdentityScope scope,
            ConsumerAccess.Directory directory) {
        if (bindings.putIfAbsent(slug, new Binding(scope, directory)) != null) {
            throw new IllegalStateException("Duplicate directory");
        }
    }

    Binding require(String slug) {
        var binding = bindings.get(slug);
        if (binding == null) {
            throw new AccessDeniedException("Consumer directory unavailable");
        }
        return binding;
    }
}
