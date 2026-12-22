package com.addavidia.platform.core.app;

record TenantApp(long id, String name, boolean enabled, long clientCount, long version) {
    record Create(String name) {
    }

    record Edit(String name, Boolean enabled, Long version) {
    }
}
