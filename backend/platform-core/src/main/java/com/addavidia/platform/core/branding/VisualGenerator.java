package com.addavidia.platform.core.branding;

import java.util.Map;

interface VisualGenerator {
    boolean enabled();
    Map<Artwork.Kind, Artwork.Asset> generate(String description) throws Exception;
}
