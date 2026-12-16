package com.addavidia.platform.core.biz;

public record BusinessDomain(long id, String code, String name, String host, String description,
        boolean enabled, long version) {

    public record Create(String code, String name, String host, String description,
            String username, String password) {
        @Override
        public String toString() {
            return "Create[code=" + code + "]";
        }
    }

    public record Edit(String name, String host, String description, Boolean enabled,
            Long version) {
    }
}
