package cc.tonyhook.davidia.core.biz;

import cc.tonyhook.davidia.core.auth.AccountProvisioner;
import cc.tonyhook.davidia.core.entry.EntryRepository;
import cc.tonyhook.davidia.core.entry.NamespaceRepository;
import org.springframework.stereotype.Component;

@Component
class BusinessBootstrap {
    private final NamespaceRepository namespaces;
    private final EntryRepository entries;
    private final AccountProvisioner accounts;

    BusinessBootstrap(
            NamespaceRepository namespaces,
            EntryRepository entries,
            AccountProvisioner accounts) {
        this.namespaces = namespaces;
        this.entries = entries;
        this.accounts = accounts;
    }

    void create(long bizId, String host, String username, String password) {
        long namespaceId = namespaces.insertPrimaryNamespace(bizId);
        entries.insertEntry(namespaceId, host);

        accounts.createBusinessAdmin(namespaceId, username, password);
    }
}
