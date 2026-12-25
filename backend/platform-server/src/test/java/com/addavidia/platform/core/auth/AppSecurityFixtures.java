package com.addavidia.platform.core.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

@EnableWebSecurity
@Import(ApiSecurity.class)
public class AppSecurityFixtures {
    @Bean
    EntryAccess access() {
        return new EntryAccess(null, null);
    }
}
