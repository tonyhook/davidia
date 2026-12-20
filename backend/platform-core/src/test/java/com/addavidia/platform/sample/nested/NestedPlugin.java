package com.addavidia.platform.sample.nested;

import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PluginDescriptor;

public record NestedPlugin(PluginDescriptor descriptor) implements BusinessPlugin {
}
