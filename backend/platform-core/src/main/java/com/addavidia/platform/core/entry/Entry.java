package com.addavidia.platform.core.entry;

/** A recognized platform or business entry. Unknown hosts never produce an entry. */
public sealed interface Entry {
    long entryId();

    String host();

    long namespaceId();

    record Core(long entryId, String host, long namespaceId) implements Entry {
    }

    record Business(long entryId, String host, long namespaceId, long bizId,
            String name) implements Entry {
    }
}
