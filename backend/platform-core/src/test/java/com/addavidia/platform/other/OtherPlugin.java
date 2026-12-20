package com.addavidia.platform.other;

import java.util.List;

import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PluginDescriptor;
import com.addavidia.platform.core.plugin.PluginResource;

public record OtherPlugin(PluginDescriptor descriptor,
        List<PluginResource> resources) implements BusinessPlugin {
}
