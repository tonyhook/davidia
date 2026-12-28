package cc.tonyhook.davidia.core.client;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;

import cc.tonyhook.davidia.core.entry.EntryResolver;
import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClientEntries {
    record Entry(long id, String host, boolean enabled, long version) {
    }

    record CreateEntry(String host) {
    }

    record EditEntry(String host, Boolean enabled, Long version) {
    }

    private final JdbcClient jdbc;

    ClientEntries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Entry> list(long bizId) {
        return jdbc.sql("""
                SELECT id, host, enabled, version FROM client_entry
                WHERE biz_id = ? ORDER BY host
                """).param(bizId).query(Entry.class).list();
    }

    @Transactional
    public Entry create(long bizId, CreateEntry input) {
        String host = EntryResolver.validateHost(input.host());

        var keys = new GeneratedKeyHolder();
        try {
            jdbc.sql("INSERT INTO client_entry (biz_id, host) VALUES (?, ?)")
                    .params(bizId, host)
                    .update(keys, "id");
        } catch (DuplicateKeyException e) {
            throw new ResourceConflictException();
        }

        return new Entry(keys.getKey().longValue(), host, true, 0);
    }

    @Transactional
    public Entry update(long bizId, long id, EditEntry input) {
        String host = EntryResolver.validateHost(input.host());
        require(input.enabled() != null && input.version() != null);

        int updated;
        try {
            updated = jdbc.sql("""
                    UPDATE client_entry SET host = ?, enabled = ?, version = version + 1
                    WHERE biz_id = ? AND id = ? AND version = ?
                    """).params(host, input.enabled(), bizId, id, input.version()).update();
        } catch (DuplicateKeyException e) {
            throw new ResourceConflictException();
        }

        if (updated == 0) {
            if (jdbc.sql("SELECT id FROM client_entry WHERE biz_id = ? AND id = ?")
                    .params(bizId, id)
                    .query(Long.class)
                    .optional()
                    .isEmpty()) {
                throw new ResourceNotFoundException();
            }
            throw new StaleVersionException();
        }

        return new Entry(id, host, input.enabled(), input.version() + 1);
    }
}
