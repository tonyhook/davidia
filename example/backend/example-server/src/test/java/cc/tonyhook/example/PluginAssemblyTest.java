package cc.tonyhook.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import cc.tonyhook.davidia.core.plugin.BusinessPlugin;
import cc.tonyhook.davidia.core.plugin.Client;
import cc.tonyhook.davidia.core.plugin.ClientPlatform;
import cc.tonyhook.davidia.core.plugin.Permission;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.RestController;

class PluginAssemblyTest {
    @Test
    void importsTheDeclarationWithoutItsControllers() {
        var declarations = ExampleApplication.class.getAnnotation(Import.class);
        try (var context = new AnnotationConfigApplicationContext(declarations.value())) {
            assertEquals(0, context.getBeansWithAnnotation(RestController.class).size());

            var plugin = context.getBean(BusinessPlugin.class);
            assertEquals("example", plugin.descriptor().slug());
            assertEquals(
                    List.of(new Permission(
                            Permission.Scope.TENANT,
                            "record:read",
                            "Read records",
                            "查看记录"),
                            new Permission(
                                    Permission.Scope.BUSINESS,
                                    "ticket:read",
                                    "Read support tickets",
                                    "查看客服工单")),
                    plugin.permissions());
            assertEquals(
                    List.of(new Client(
                            "miniapp",
                            "Records",
                            "示例记录",
                            Set.of(ClientPlatform.WECHAT_MINI_PROGRAM))),
                    plugin.clients());
        }
    }
}
