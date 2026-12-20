package com.addavidia.platform.charts;

import java.util.List;

import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PermissionResource;
import com.addavidia.platform.core.plugin.PluginDescriptor;
import com.addavidia.platform.core.plugin.PluginResource;

public class ChartPlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("test-charts", "Charts", "1");
    }

    @Override
    public List<PluginResource> resources() {
        return List.of(new PermissionResource("record:read", "Read records", "查看记录"));
    }
}
