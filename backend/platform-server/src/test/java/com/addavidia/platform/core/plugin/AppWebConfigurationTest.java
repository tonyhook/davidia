package com.addavidia.platform.core.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.List;

import com.addavidia.platform.core.app.AppWebFixtures;
import com.addavidia.platform.core.auth.AppSecurityFixtures;
import com.addavidia.platform.sample.SampleApp;
import com.addavidia.platform.sample.SamplePlugin;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class AppWebConfigurationTest {
    private static final String BASE = "/api/apps/plugins/sample";
    private static final String REF = "https://servicewechat.com/wxA/devtools/page-frame.html";

    @EnableWebMvc
    static class Web {
    }

    private MockMvc mvc(
            AnnotationConfigWebApplicationContext context,
            StringRedisTemplate redis) {
        var plugins = new PluginRegistry(List.of(new SamplePlugin("sample")));
        var web = new AppWebConfiguration(
                plugins,
                new AppWebFixtures(),
                redis,
                Duration.ofMinutes(1));

        context.setServletContext(new MockServletContext());
        context.addBeanFactoryPostProcessor(factory -> {
            factory.registerSingleton("plugins", plugins);
            factory.registerSingleton("webConfig", web);
        });
        context.register(Web.class,
                AppSecurityFixtures.class,
                PluginWebConfiguration.class,
                SampleApp.class);
        context.refresh();

        return MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
    }

    @Test
    void anonymousRequestsNeedNoSessionStore() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            var mvc = mvc(context, null);

            assertEquals(401,
                    mvc.perform(
                            get("/api/me").header("Authorization", "Bearer " + "a".repeat(43)))
                            .andReturn()
                            .getResponse()
                            .getStatus());

            var home = mvc.perform(get(BASE + "/home").header("Referer", REF)
                    .param("appId", "999")
                    .param("openId", "fake")).andReturn().getResponse();
            assertEquals("100:false", home.getContentAsString());
            assertEquals("no-store", home.getHeader("Cache-Control"));

            assertEquals(400,
                    mvc.perform(get(BASE + "/home").header("X-Wechat-AppId", "wxA"))
                            .andReturn()
                            .getResponse()
                            .getStatus());
            assertEquals(400,
                    mvc.perform(get(BASE + "/home").header("Referer", REF + ".example"))
                            .andReturn()
                            .getResponse()
                            .getStatus());

            assertEquals(401,
                    mvc.perform(post(BASE + "/logout").header("Referer", REF))
                            .andReturn()
                            .getResponse()
                            .getStatus());
            assertEquals(401,
                    mvc.perform(get(BASE + "/home").header("Referer", REF)
                            .header("Authorization", "Bearer invalid"))
                            .andReturn()
                            .getResponse()
                            .getStatus());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "DAVIDIA_TEST_REDIS_PORT", matches = "[0-9]+")
    void acceptsOnlyTheIssuingClientUntilLogout() throws Exception {
        var factory = new LettuceConnectionFactory(
                "127.0.0.1",
                Integer.parseInt(System.getenv("DAVIDIA_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();

        try (var context = new AnnotationConfigWebApplicationContext()) {
            var redis = new StringRedisTemplate(factory);
            var mvc = mvc(context, redis);

            var token = mvc.perform(post(BASE + "/login").header("Referer", REF))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            assertEquals("100:true",
                    mvc.perform(get(BASE + "/home").header("Referer", REF)
                            .header("Authorization", "Bearer " + token))
                            .andReturn()
                            .getResponse()
                            .getContentAsString());

            assertEquals(401,
                    mvc.perform(get(BASE + "/home").header("Referer", REF.replace("wxA", "wxB"))
                            .header("Authorization", "Bearer " + token))
                            .andReturn()
                            .getResponse()
                            .getStatus());

            assertEquals(200,
                    mvc.perform(post(BASE + "/logout").header("Referer", REF)
                            .header("Authorization", "Bearer " + token))
                            .andReturn()
                            .getResponse()
                            .getStatus());

            assertEquals(401,
                    mvc.perform(get(BASE + "/home").header("Referer", REF)
                            .header("Authorization", "Bearer " + token))
                            .andReturn()
                            .getResponse()
                            .getStatus());
        } finally {
            factory.destroy();
        }
    }
}
