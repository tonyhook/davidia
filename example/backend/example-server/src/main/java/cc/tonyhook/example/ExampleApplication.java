package cc.tonyhook.example;

import cc.tonyhook.davidia.DavidiaHost;
import cc.tonyhook.example.plugin.ExamplePlugin;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Import;

@DavidiaHost
@Import(ExamplePlugin.class)
public class ExampleApplication {
    public static void main(String[] args) {
        SpringApplication.run(ExampleApplication.class, args);
    }
}
