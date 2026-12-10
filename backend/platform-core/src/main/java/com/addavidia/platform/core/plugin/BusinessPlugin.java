package com.addavidia.platform.core.plugin;

import java.util.List;

/** Spring discovers one entry bean per installed business plugin. */
public interface BusinessPlugin {
    PluginDescriptor descriptor();

    default List<PluginResource> resources() {
        return List.of();
    }
}
