package com.addavidia.platform.core.entry;

import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class EntryResolver {
    private final EntryRepository entries;
    private final String coreHost;

    EntryResolver(
            EntryRepository entries,
            @Value("${davidia.global-host:localhost}") String globalHost) {
        this.entries = entries;
        this.coreHost = normalize(globalHost);
    }

    public Optional<Entry> resolve(String host) {
        String normalized = normalize(host);
        if (coreHost.equals(normalized)) {
            return core().map(Entry.class::cast);
        }
        return entries.findEnabledBusiness(normalized).map(Entry.class::cast);
    }

    public Optional<Entry.Core> core() {
        return entries.findCore(coreHost);
    }

    public boolean isCoreHost(String host) {
        return coreHost.equals(normalize(host));
    }

    public static String normalize(String host) {
        return host.toLowerCase(Locale.ROOT).replaceFirst("[.]$", "");
    }
}
