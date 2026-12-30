package cc.tonyhook.davidia.core.plugin;

/** The deployment resolved for this request. It carries no consumer identity. */
public record ClientDeployment(long id, long bizId, String clientSlug,
        ClientPlatform platform) {
}
