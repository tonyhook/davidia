package com.addavidia.platform.core.branding;

/** No credentials or other domain fields cross the event boundary. */
public record BrandingRequested(long domainId) {
}
