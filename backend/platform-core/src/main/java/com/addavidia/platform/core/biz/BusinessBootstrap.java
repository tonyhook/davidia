package com.addavidia.platform.core.biz;

import java.sql.Connection;

import com.addavidia.platform.core.auth.AccountProvisioner;
import com.addavidia.platform.core.entry.EntryRepository;
import com.addavidia.platform.core.entry.NamespaceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

@Component
public final class BusinessBootstrap {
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

    /** Uses the plugin migration's transaction and an independent, random password. */
    public static long insert(Connection connection, long bizId, String host) {
        var jdbc = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        var entries = new EntryRepository(jdbc);

        long namespaceId = new NamespaceRepository(jdbc).insertPrimaryNamespace(bizId);
        long entryId = entries.insertEntry(namespaceId, host);
        AccountProvisioner.seedBusinessAdmin(jdbc, bizId, namespaceId);
        return entryId;
    }

    void create(long bizId, String host, String username, String password) {
        long namespaceId = namespaces.insertPrimaryNamespace(bizId);
        entries.insertEntry(namespaceId, host);
        accounts.createBusinessAdmin(namespaceId, username, password);
    }
}
