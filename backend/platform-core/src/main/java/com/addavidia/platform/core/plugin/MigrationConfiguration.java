package com.addavidia.platform.core.plugin;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class MigrationConfiguration {
    @Bean
    FlywayMigrationStrategy migrationStrategy(PluginRegistry plugins) {
        return core -> {
            core.migrate();

            for (String slug : plugins.installed().keySet().stream().sorted().toList()) {
                // Core has populated the schema. Start each new plugin history before V1.
                configure(Flyway.configure(), slug)
                        .dataSource(core.getConfiguration().getDataSource())
                        .baselineOnMigrate(true)
                        .baselineVersion("0")
                        .load()
                        .migrate();
            }
        };
    }

    @Bean
    FlywayConfigurationCustomizer coreMigrations() {
        return configuration -> configure(configuration, "core");
    }

    private static FluentConfiguration configure(
            FluentConfiguration configuration,
            String slug) {
        String name = slug.replace('-', '_');
        return configuration.locations("classpath:db/migration/" + name)
                .table("flyway_history_" + name);
    }
}
