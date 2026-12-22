package com.addavidia.platform.core.app;

record AppClient(long id, String name, ClientType clientType, boolean enabled,
        String wechatAppId, long version) {
    record Edit(String name, ClientType clientType, Boolean enabled, Long version) {
    }

    record Register(String name, ClientType clientType, String wechatAppId, String appSecret) {
        @Override
        public String toString() {
            return "Register[redacted]";
        }
    }
}
