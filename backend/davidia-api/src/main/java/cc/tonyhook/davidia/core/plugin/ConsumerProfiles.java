package cc.tonyhook.davidia.core.plugin;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** The plugin owns identity matching, all displayed values and all editing operations. */
public interface ConsumerProfiles extends ConsumerAccess.Directory {
    record Field(String key, String zh, String en) {
        private static final Set<String> RESERVED_KEYS = Set.of(
                "key",
                "enabled",
                "display",
                "version",
                "constructor",
                "prototype",
                "actions",
                "items",
                "values",
                "toString",
                "valueOf",
                "hasOwnProperty");

        public Field {
            if (key == null || !key.matches("[a-z][a-zA-Z0-9_]{0,62}")
                    || RESERVED_KEYS.contains(key)) {
                throw new IllegalArgumentException("Invalid directory field key");
            }

            if (zh == null || zh.isBlank() || en == null || en.isBlank()) {
                throw new IllegalArgumentException("Missing directory field label");
            }
        }
    }

    record Profile(String key, String display, boolean enabled, Map<String, String> values) {
    }

    record Page(List<Profile> items, long total) {
    }

    record Query(String search, int page, int size, String sort, boolean descending) {
    }

    List<Field> fields();

    Page search(long tenantId, Query query);
}
