package com.addavidia.platform.core.app;

import java.util.List;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AppClientService {
    private final TenantAppService apps;
    private final AppClientRepository clients;

    AppClientService(TenantAppService apps, AppClientRepository clients) {
        this.apps = apps;
        this.clients = clients;
    }

    List<AppClient> list(TenantScope scope, long appId) {
        apps.get(scope, appId);
        return clients.findAll(scope, appId);
    }

    @Transactional
    public AppClient update(
            TenantScope scope,
            long appId,
            long clientId,
            AppClient.Edit input) {
        if (input.version() == null || input.enabled() == null || input.clientType() == null) {
            throw new InvalidInputException();
        }
        boolean updated = clients.update(scope,
                appId,
                clientId,
                TenantAppService.validName(input.name()),
                input.clientType(),
                input.enabled(),
                input.version());
        var client = clients.findById(scope, appId, clientId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!updated) {
            throw new StaleVersionException();
        }
        return client;
    }
}
