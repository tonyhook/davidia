package com.addavidia.platform.core.app;

import java.util.List;
import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TenantAppService {
    private final TenantAppRepository apps;

    TenantAppService(TenantAppRepository apps) {
        this.apps = apps;
    }

    List<TenantApp> list(TenantScope scope) {
        return apps.findAll(scope);
    }

    TenantApp get(TenantScope scope, long id) {
        return apps.findById(scope, id).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public TenantApp create(TenantScope scope, TenantApp.Create input) {
        long id = apps.insert(scope, validName(input.name()))
                .orElseThrow(ResourceNotFoundException::new);
        return get(scope, id);
    }

    @Transactional
    public TenantApp update(TenantScope scope, long id, TenantApp.Edit input) {
        if (input.version() == null || input.enabled() == null) {
            throw new InvalidInputException();
        }
        boolean updated = apps
                .update(scope, id, validName(input.name()), input.enabled(), input.version());
        var app = get(scope, id);
        if (!updated) {
            throw new StaleVersionException();
        }
        return app;
    }

    static String validName(String name) {
        if (name == null || name.isBlank() || name.length() > 128) {
            throw new InvalidInputException();
        }
        return name.strip();
    }
}
