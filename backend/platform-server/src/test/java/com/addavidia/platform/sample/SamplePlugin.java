package com.addavidia.platform.sample;

import java.util.List;

import com.addavidia.platform.core.plugin.AppRestController;
import com.addavidia.platform.core.plugin.BusinessPlugin;
import com.addavidia.platform.core.plugin.MemberOnly;
import com.addavidia.platform.core.plugin.PermissionResource;
import com.addavidia.platform.core.plugin.PluginResource;
import com.addavidia.platform.core.plugin.RequirePermission;
import com.addavidia.platform.core.plugin.PluginDescriptor;
import com.addavidia.platform.core.plugin.TenantRestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

public record SamplePlugin(String slug) implements BusinessPlugin {
    @Override
    public PluginDescriptor descriptor() {
        return new PluginDescriptor(slug, "Sample", "1");
    }

    @Override
    public List<PluginResource> resources() {
        return List.of(new PermissionResource("record:read", "Read records", "查看记录"));
    }

    @AppRestController
    public static class MissingAppPolicy {
        @GetMapping("/anonymous")
        String anonymous() {
            return "anonymous";
        }
    }

    @TenantRestController
    @RequestMapping("/records")
    public static class TenantRoutes {
        @GetMapping("/{id}")
        @RequirePermission("test-charts:record:read")
        String record() {
            return "record";
        }
    }

    @TenantRestController
    public static class MemberRoutes {
        @GetMapping("/avatar")
        @MemberOnly
        String avatar() {
            return "avatar";
        }
    }

    @RestController
    public static class Routes {
        @GetMapping("/profile")
        @MemberOnly
        String profile() {
            return "plugin";
        }
    }

    @TenantRestController
    public static class Missing {
        @GetMapping("/records")
        String records() {
            return "records";
        }
    }

    @TenantRestController
    public static class Conflicting {
        @GetMapping("/records")
        @MemberOnly
        @RequirePermission("test-charts:record:read")
        String records() {
            return "records";
        }
    }

    @TenantRestController
    public static class Unknown {
        @GetMapping("/records")
        @RequirePermission("test-charts:record:edit")
        String records() {
            return "records";
        }
    }
}
