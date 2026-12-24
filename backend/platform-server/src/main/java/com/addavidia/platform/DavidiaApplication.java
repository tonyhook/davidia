package com.addavidia.platform;

import com.addavidia.platform.core.auth.CorePasswordCommand;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@SpringBootApplication
public class DavidiaApplication {
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("reset-admin-password")) {
            reset(args);
            return;
        }
        SpringApplication.run(DavidiaApplication.class, args);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnNotWebApplication
    static class LocalConfiguration {
    }

    private static void reset(String[] args) {
        if (args.length != 3 || !args[1].equals("--username") || args[2].isBlank()) {
            throw new IllegalArgumentException("Expected reset-admin-password --username NAME");
        }
        var console = System.console();
        if (console == null) {
            throw new IllegalStateException("Interactive terminal required");
        }
        var application = new SpringApplication(LocalConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        try (var context = application.run()) {
            var env = context.getEnvironment();
            var db = new DriverManagerDataSource(
                    env.getRequiredProperty("spring.datasource.url"),
                    env.getRequiredProperty("spring.datasource.username"),
                    env.getRequiredProperty("spring.datasource.password"));
            CorePasswordCommand.run(db, console, args[2]);
        }
    }
}
