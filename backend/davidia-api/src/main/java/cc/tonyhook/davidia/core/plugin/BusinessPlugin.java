package cc.tonyhook.davidia.core.plugin;

import java.util.List;

/** The host imports each declaration before starting its business components. */
public interface BusinessPlugin {
    PluginDescriptor descriptor();

    default List<Permission> permissions() {
        return List.of();
    }

    default List<Client> clients() {
        return List.of();
    }
}
