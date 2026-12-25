package com.addavidia.platform.core.app;

public record AppSession(String identifier, String subject, String payload) {
    public AppSession {
        if (identifier == null || identifier.isBlank()
                || subject != null && subject.isBlank()) {
            throw new IllegalArgumentException("Invalid session identity");
        }
    }

    @Override
    public String toString() {
        return "AppSession";
    }
}
