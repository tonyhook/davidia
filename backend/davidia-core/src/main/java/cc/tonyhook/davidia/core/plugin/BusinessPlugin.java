package cc.tonyhook.davidia.core.plugin;

import java.util.List;

/** Spring discovers one entry bean per installed business plugin. */
public interface BusinessPlugin {
    PluginDescriptor descriptor();

    default List<Permission> permissions() {
        return List.of();
    }

    default List<Client> clients() {
        return List.of();
    }
}
