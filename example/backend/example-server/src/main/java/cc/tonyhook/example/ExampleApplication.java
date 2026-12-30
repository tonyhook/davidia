package cc.tonyhook.example;

import cc.tonyhook.davidia.DavidiaHost;
import org.springframework.boot.SpringApplication;

@DavidiaHost
public class ExampleApplication {
    public static void main(String[] args) {
        SpringApplication.run(ExampleApplication.class, args);
    }
}
