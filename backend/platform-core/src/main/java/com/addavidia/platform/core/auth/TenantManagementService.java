package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.auth.TenantManagement.CreateTenant;
import com.addavidia.platform.core.auth.TenantManagement.EditTenant;
import com.addavidia.platform.core.auth.TenantManagement.Tenant;
import com.addavidia.platform.core.auth.TenantManagement.TenantEntry;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TenantManagementService {
    private static final int MAX_NAME_LENGTH = 128;
    private final TenantRepository tenants;
    private final AccountProvisioner accounts;

    TenantManagementService(
            TenantRepository tenants,
            AccountProvisioner accounts) {
        this.tenants = tenants;
        this.accounts = accounts;
    }

    List<TenantEntry> listEntries(long bizId) {
        return tenants.findEntries(bizId);
    }

    List<Tenant> list(long bizId) {
        return tenants.findAll(bizId);
    }

    @Transactional
    public Tenant create(long bizId, CreateTenant input) {
        long namespaceId = namespaceId(bizId, input.namespaceId());

        long tenantId = tenants.insert(namespaceId, name(input.name()));
        accounts.createTenantAdmin(namespaceId,
                tenantId,
                input.username(),
                input.password(),
                input.administratorId());
        return tenant(bizId, tenantId);
    }

    @Transactional
    public Tenant update(long bizId, long id, EditTenant input) {
        require(input.enabled() != null && input.version() != null);
        boolean updated = tenants
                .update(bizId, id, name(input.name()), input.enabled(), input.version());
        Tenant result = tenant(bizId, id);
        if (!updated) {
            throw new StaleVersionException();
        }
        return result;
    }

    private long namespaceId(long bizId, Long selected) {
        var entries = tenants.findEntries(bizId);
        if (selected == null) {
            require(entries.size() == 1);
            return entries.getFirst().namespaceId();
        }
        require(entries.stream().anyMatch(entry -> entry.namespaceId() == selected));
        return selected;
    }

    private Tenant tenant(long bizId, long id) {
        return tenants.findById(bizId, id).orElseThrow(ResourceNotFoundException::new);
    }

    private static String name(String value) {
        require(value != null && !value.isBlank() && value.length() <= MAX_NAME_LENGTH);
        return value.strip();
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new InvalidInputException();
        }
    }
}
