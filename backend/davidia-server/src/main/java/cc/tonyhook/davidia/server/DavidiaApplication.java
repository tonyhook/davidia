package cc.tonyhook.davidia.server;

import cc.tonyhook.davidia.DavidiaHost;
import org.springframework.boot.SpringApplication;

@DavidiaHost
public class DavidiaApplication {
    public static void main(String[] args) {
        SpringApplication.run(DavidiaApplication.class, args);
    }
}
