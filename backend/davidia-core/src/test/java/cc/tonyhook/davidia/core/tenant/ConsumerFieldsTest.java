package cc.tonyhook.davidia.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import cc.tonyhook.davidia.core.plugin.ConsumerAccess.IdentityScope;
import cc.tonyhook.davidia.core.plugin.ConsumerAccess.Subject;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles;
import cc.tonyhook.davidia.core.plugin.ConsumerProfiles.Field;
import org.junit.jupiter.api.Test;

class ConsumerFieldsTest {
    private record Profiles(List<Field> fields) implements ConsumerProfiles {
        public Optional<Subject> subject(long tenantId, String key) {
            return Optional.empty();
        }

        public Page search(long tenantId, Query query) {
            return new Page(List.of(), 0);
        }
    }

    @Test
    void directoryRegistersDistinctColumnsInDisplayOrder() {
        var phone = new Field("phone", "手机号", "Phone");
        var staff = new Field("staff", "工号", "Employee ID");
        var profiles = new Profiles(List.of(staff, phone));

        var binding = new ConsumerDirectories.Binding(IdentityScope.TENANT, profiles);
        assertEquals(List.of(staff, phone), binding.fields());

        var duplicate = new Profiles(List.of(phone, new Field("phone", "办公室", "Office")));
        assertThrows(IllegalArgumentException.class,
                () -> new ConsumerDirectories.Binding(IdentityScope.TENANT, duplicate));

        assertThrows(IllegalArgumentException.class,
                () -> new Field("enabled", "状态", "Status"));
    }
}
