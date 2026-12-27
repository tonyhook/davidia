package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.entry.EntryRepository;
import cc.tonyhook.davidia.core.entry.EntryResolver;
import cc.tonyhook.davidia.core.entry.NamespaceRepository;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.tenant.TenantManagement.AppointAdministrator;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.CreateTenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditEntry;
import cc.tonyhook.davidia.core.tenant.TenantManagement.EditTenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.Tenant;
import cc.tonyhook.davidia.core.tenant.TenantManagement.TenantEntry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TenantManagementService {
    private static final int MAX_NAME_LENGTH = 128;

    private final TenantRepository tenants;
    private final AccountProvisioner accounts;
    private final NamespaceRepository namespaces;
    private final EntryRepository entries;
    private final EntryResolver resolver;

    TenantManagementService(
            TenantRepository tenants,
            AccountProvisioner accounts,
            NamespaceRepository namespaces,
            EntryRepository entries,
            EntryResolver resolver) {
        this.tenants = tenants;
        this.accounts = accounts;
        this.namespaces = namespaces;
        this.entries = entries;
        this.resolver = resolver;
    }

    List<TenantEntry> listEntries(long bizId) {
        return tenants.findEntries(bizId);
    }

    @Transactional
    public TenantEntry createEntry(long bizId, CreateEntry input) {
        String host = resolver.validateBusinessHost(input.host());
        long namespaceId = namespaces.insertAdditionalNamespace(bizId);
        try {
            entries.insertEntry(namespaceId, host);
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }

        return new TenantEntry(namespaceId, host, false);
    }

    @Transactional
    public TenantEntry updateEntry(long bizId, long namespaceId, EditEntry input) {
        String host = resolver.validateBusinessHost(input.host());
        require(input.previousHost() != null);
        String current = entries.lockAdditionalHost(bizId, namespaceId)
                .orElseThrow(ResourceNotFoundException::new);
        if (!current.equals(input.previousHost())) {
            throw new StaleVersionException();
        }

        try {
            entries.updateAdditionalHost(bizId, namespaceId, host);
        } catch (DuplicateKeyException duplicate) {
            throw new ResourceConflictException();
        }

        return new TenantEntry(namespaceId, host, false);
    }

    List<TenantManagement.Candidate> candidates(long bizId, long namespaceId) {
        return tenants.candidates(bizId, namespaceId);
    }

    List<Tenant> list(long bizId) {
        return tenants.findAll(bizId);
    }

    @Transactional
    public Tenant create(long bizId, CreateTenant input) {
        long namespaceId = namespaceId(bizId, input.namespaceId());

        long tenantId = tenants.insert(namespaceId, name(input.name()));
        long userId = administrator(namespaceId,
                tenantId,
                new AppointAdministrator(
                        input.administratorId(),
                        input.username(),
                        input.password()));
        long memberId = tenants.insertMember(namespaceId, tenantId, userId);
        tenants.grantRole(memberId, TenantPlatformRole.TENANT_ADMIN);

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

    @Transactional
    public Tenant recover(long bizId, long id, AppointAdministrator input) {
        long namespaceId = tenants.lockEnabled(id);
        tenant(bizId, id);
        if (!tenants.lockAdministrators(id).isEmpty()) {
            throw new ResourceConflictException();
        }

        long userId = administrator(namespaceId, id, input);
        long memberId = tenants.ensureMember(namespaceId, id, userId);
        tenants.grantRole(memberId, TenantPlatformRole.TENANT_ADMIN);
        return tenant(bizId, id);
    }

    private long administrator(long namespaceId, long tenantId, AppointAdministrator input) {
        if (input.administratorId() == null) {
            try {
                return accounts.createTenantAccount(namespaceId,
                        tenantId,
                        input.username(),
                        input.password());
            } catch (DuplicateKeyException duplicate) {
                throw new ResourceConflictException();
            }
        }

        require(input.username() == null && input.password() == null);
        require(tenants.lockCandidate(namespaceId, input.administratorId()));
        return input.administratorId();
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
}
