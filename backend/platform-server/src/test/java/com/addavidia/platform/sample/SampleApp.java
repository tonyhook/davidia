package com.addavidia.platform.sample;

import com.addavidia.platform.core.app.AppScope;
import com.addavidia.platform.core.app.AppSession;
import com.addavidia.platform.core.app.AppSessions;
import com.addavidia.platform.core.plugin.AppEndpoint;
import com.addavidia.platform.core.plugin.AppRestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

@AppRestController
public class SampleApp {
    @AppEndpoint(anonymous = true)
    @GetMapping("/home")
    String home(AppScope scope, AppSessions sessions) {
        return scope.appId() + ":" + sessions.current().isPresent();
    }

    @AppEndpoint(anonymous = true)
    @PostMapping("/login")
    String login(AppSessions sessions) {
        return sessions.create(new AppSession("open", "parent", "opaque"));
    }

    @AppEndpoint
    @PostMapping("/logout")
    void logout(AppSessions sessions) {
        sessions.logout();
    }
}
