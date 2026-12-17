package com.addavidia.platform.core.branding;

record BrandingJob(State state, long startedAt) {
    enum State {
        EMPTY,
        RUNNING,
        READY,
        FAILED
    }

    record Preview(byte[] illustration, byte[] icon) {
    }
}
