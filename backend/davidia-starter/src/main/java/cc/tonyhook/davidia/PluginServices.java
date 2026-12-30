package cc.tonyhook.davidia;

import java.util.Map;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;

interface PluginServices {
    Map<String, Object> bind(BusinessPlugin plugin);
}
