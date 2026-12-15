package com.addavidia.platform.core.auth;

record AdminCredentials(String username, String passwordHash) {
    @Override
    public String toString() {
        return "AdminCredentials[username=" + username + "]";
    }
}
