package com.addavidia.platform.core.app;

import java.util.List;

import com.addavidia.platform.core.auth.RequireTenantRole;
import com.addavidia.platform.core.auth.TenantPlatformRole;
import com.addavidia.platform.core.auth.TenantScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
@RequestMapping("/api/tenants/{tenantId}/apps/{appId}/clients")
class AppClientController extends AbstractAppManagementController {
    private final AppClientService clients;

    AppClientController(AppClientService clients) {
        this.clients = clients;
    }

    @GetMapping
    List<AppClient> list(
            TenantScope scope,
            @PathVariable long appId) {
        return clients.list(scope, appId);
    }

    @PutMapping("/{clientId}")
    AppClient update(
            TenantScope scope,
            @PathVariable long appId,
            @PathVariable long clientId,
            @RequestBody AppClient.Edit input) {
        return clients.update(scope, appId, clientId, input);
    }
}
