package cc.tonyhook.davidia.core.entry;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.Locale;
import java.util.Optional;

import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class EntryResolver {
    private static final int MAX_HOST_LENGTH = 253;

    private final EntryRepository entries;
    private final PluginRegistry plugins;
    private final String coreHost;

    EntryResolver(
            EntryRepository entries,
            PluginRegistry plugins,
            @Value("${davidia.global-host:localhost}") String globalHost) {
        this.entries = entries;
        this.plugins = plugins;
        this.coreHost = normalize(globalHost);
    }

    public Optional<Entry> resolve(String host) {
        String normalized = normalize(host);
        if (coreHost.equals(normalized)) {
            return core().map(Entry.class::cast);
        }

        return entries.findEnabledBusiness(normalized)
                .filter(entry -> installed(entry.pluginSlug()))
                .map(Entry.class::cast);
    }

    public boolean installed(String pluginSlug) {
        return plugins.installed().containsKey(pluginSlug);
    }

    public Optional<Entry.Core> core() {
        return entries.findCore(coreHost);
    }

    public boolean isCoreHost(String host) {
        return coreHost.equals(normalize(host));
    }

    public String validateBusinessHost(String value) {
        String host = validateHost(value);
        require(!isCoreHost(host));
        return host;
    }

    public static String validateHost(String value) {
        require(value != null);

        String host = normalize(value.strip());
        require(!host.isEmpty() && host.length() <= MAX_HOST_LENGTH);

        for (String label : host.split("[.]", -1)) {
            require(label.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"));
        }

        return host;
    }

    public static String normalize(String host) {
        return host.toLowerCase(Locale.ROOT).replaceFirst("[.]$", "");
    }
}
