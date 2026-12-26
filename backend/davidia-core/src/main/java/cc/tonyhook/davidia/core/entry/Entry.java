package cc.tonyhook.davidia.core.entry;

/** A recognized platform or business entry. Unknown hosts never produce an entry. */
public sealed interface Entry {
    long entryId();

    String host();

    long namespaceId();

    record Core(long entryId, String host, long namespaceId) implements Entry {
    }

    record Business(long entryId, String host, long namespaceId, long bizId, String pluginSlug,
            String name) implements Entry {
    }
}
