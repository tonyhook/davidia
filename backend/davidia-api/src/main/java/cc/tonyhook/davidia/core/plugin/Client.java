package cc.tonyhook.davidia.core.plugin;

import java.util.Set;

/** A client codebase declared by a plugin, independent of its deployments. */
public record Client(String slug, String en, String zh,
        Set<ClientPlatform> platforms) {
    public Client {
        if (en == null || en.isBlank() || zh == null || zh.isBlank()) {
            throw new IllegalArgumentException("Client labels required");
        }
        if (platforms == null || platforms.isEmpty()) {
            throw new IllegalArgumentException("Client platforms required");
        }
        platforms = Set.copyOf(platforms);
    }
}
