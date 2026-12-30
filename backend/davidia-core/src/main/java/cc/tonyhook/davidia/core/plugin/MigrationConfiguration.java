package cc.tonyhook.davidia.core.plugin;

import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class MigrationConfiguration {
    @Bean
    FlywayConfigurationCustomizer coreMigrations() {
        return configuration -> configuration.locations("classpath:db/migration/core")
                .table("flyway_history_core");
    }
}
