package cc.tonyhook.davidia;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * Host authentication and deployment stay on the incoming request. Spring MVC's cached paths and
 * context objects belong to the Spring copy that produced them.
 */
final class PluginWebScope extends HttpServletRequestWrapper {
    private final ServletContext context;
    private final Map<String, Object> attributes = new HashMap<>();

    PluginWebScope(HttpServletRequest request, ServletContext context) {
        super(request);
        this.context = context;
    }

    @Override
    public ServletContext getServletContext() {
        return context;
    }

    @Override
    public Object getAttribute(String name) {
        return local(name) ? attributes.get(name) : super.getAttribute(name);
    }

    @Override
    public void setAttribute(String name, Object value) {
        if (!local(name)) {
            super.setAttribute(name, value);
        } else if (value == null) {
            attributes.remove(name);
        } else {
            attributes.put(name, value);
        }
    }

    @Override
    public void removeAttribute(String name) {
        if (local(name)) {
            attributes.remove(name);
        } else {
            super.removeAttribute(name);
        }
    }

    @Override
    public Enumeration<String> getAttributeNames() {
        var names = Collections.list(super.getAttributeNames());
        names.removeIf(PluginWebScope::local);
        names.addAll(attributes.keySet());
        return Collections.enumeration(names);
    }

    private static boolean local(String name) {
        return name.startsWith("org.springframework.");
    }

    static ServletConfig config(ServletConfig config, ClassLoader loader) {
        var root = config.getServletContext();
        var attributes = new ConcurrentHashMap<String, Object>();
        var context = (ServletContext) Proxy.newProxyInstance(loader,
                new Class<?>[]{ServletContext.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getAttribute" :
                            return attributes.get(args[0]);
                        case "getAttributeNames" :
                            return Collections.enumeration(attributes.keySet());
                        case "setAttribute" :
                            if (args[1] == null) {
                                attributes.remove(args[0]);
                            } else {
                                attributes.put((String) args[0], args[1]);
                            }
                            return null;
                        case "removeAttribute" :
                            attributes.remove(args[0]);
                            return null;
                        case "getClassLoader" :
                            return loader;
                        case "equals" :
                            return proxy == args[0];
                        case "hashCode" :
                            return System.identityHashCode(proxy);
                        default :
                            try {
                                return method.invoke(root, args);
                            } catch (InvocationTargetException failure) {
                                throw failure.getCause();
                            }
                    }
                });
        return new ServletConfig() {
            public String getServletName() {
                return config.getServletName();
            }

            public ServletContext getServletContext() {
                return context;
            }

            public String getInitParameter(String name) {
                return config.getInitParameter(name);
            }

            public Enumeration<String> getInitParameterNames() {
                return config.getInitParameterNames();
            }
        };
    }
}
