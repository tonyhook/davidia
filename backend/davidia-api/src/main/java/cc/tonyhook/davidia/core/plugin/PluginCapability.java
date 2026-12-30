package cc.tonyhook.davidia.core.plugin;

/** A platform service exposed to each installed plugin under its public contract. */
public interface PluginCapability<T> {
    Class<T> type();

    T bind(BusinessPlugin plugin);
}
