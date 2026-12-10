package com.addavidia.platform.example;

import java.util.List;

import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.PermissionResource;
import com.addavidia.platform.core.plugin.PluginDescriptor;
import com.addavidia.platform.core.plugin.PluginResource;
import org.springframework.stereotype.Component;

@Component
public class ExamplePlugin implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor("example", "Example", "0.0.1-SNAPSHOT");
    }

    @Override
    public List<PluginResource> resources() {
        return List.of(new PermissionResource("record:read", "Read records", "查看记录"));
    }
}
