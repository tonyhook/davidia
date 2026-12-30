package cc.tonyhook.davidia.core.plugin;

import java.util.Map;

import jakarta.servlet.Servlet;
import jakarta.servlet.ServletConfig;

/** The two sides may load different copies of Spring. Keep the handoff Servlet-only. */
public interface PluginBootstrap {
    Servlet start(
            BusinessPlugin plugin,
            Map<String, Object> services,
            ServletConfig config,
            String location) throws Exception;
}
