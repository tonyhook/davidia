package cc.tonyhook.davidia;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

import cc.tonyhook.davidia.boot.PluginDefaults;
import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.PluginBootstrap;
import jakarta.servlet.Servlet;
import jakarta.servlet.ServletConfig;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.context.logging.LoggingApplicationListener;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;

public final class PluginApplication implements PluginBootstrap {
    @Override
    public Servlet start(
            BusinessPlugin plugin,
            Map<String, Object> services,
            ServletConfig config,
            String location) throws Exception {
        var loader = plugin.getClass().getClassLoader();
        var context = new GenericWebApplicationContext(config.getServletContext());
        context.setClassLoader(loader);
        var application = new SpringApplication(
                PluginMvc.class,
                ApiExceptionHandler.class,
                PluginDefaults.class);
        application.setListeners(application.getListeners()
                .stream()
                .filter(l -> !(l instanceof LoggingApplicationListener))
                .toList());
        application.setApplicationContextFactory(type -> context);
        application.setRegisterShutdownHook(false);
        application.setLogStartupInfo(false);
        application.setBannerMode(Banner.Mode.OFF);
        application.addInitializers(child -> {
            var beans = child.getBeanFactory();
            // DriverManager retains registered drivers even after a pool closes.
            if (loader == PluginApplication.class.getClassLoader()) {
                context.getDefaultListableBeanFactory()
                        .registerDisposableBean(
                                "davidiaJdbcDrivers",
                                () -> releaseDrivers(loader));
            }
            beans.registerSingleton(plugin.getClass().getName(), plugin);
            services.forEach(beans::registerSingleton);
            String root = plugin.getClass().getPackageName();
            AutoConfigurationPackages.register(context, root);
            new ClassPathBeanDefinitionScanner(context).scan(root);
        });
        try {
            application.run("--spring.config.location=" + location);
            var servlet = new DispatcherServlet(context);
            servlet.init(config);
            return servlet;
        } catch (Exception | Error error) {
            context.close();
            throw error;
        }
    }

    private static void releaseDrivers(ClassLoader loader) throws SQLException {
        for (var driver : DriverManager.drivers().toList()) {
            if (driver.getClass().getClassLoader() == loader) {
                DriverManager.deregisterDriver(driver);
            }
        }
    }
}
