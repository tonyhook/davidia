package com.addavidia.platform.example;

import com.addavidia.platform.core.app.AppSession;
import com.addavidia.platform.core.app.AppSessions;
import com.addavidia.platform.core.plugin.AppEndpoint;
import com.addavidia.platform.core.plugin.AppRestController;
import com.addavidia.platform.core.wechat.WechatService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

@AppRestController
class ExampleAppController {
    record Home(String title, boolean signedIn) {
    }

    record Login(String code) {
        @Override
        public String toString() {
            return "Login";
        }
    }

    @AppEndpoint(anonymous = true)
    @GetMapping("/home")
    Home home(AppSessions sessions) {
        return new Home("Example", sessions.current().isPresent());
    }

    @AppEndpoint(anonymous = true)
    @PostMapping("/login")
    ResponseEntity<Void> login(
            WechatService wechat,
            AppSessions sessions,
            @RequestBody Login input) {
        var identity = wechat.exchange(input.code());
        String token = sessions.create(new AppSession(identity.openId(), null, null));

        return ResponseEntity.noContent()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
    }

    @AppEndpoint
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(AppSessions sessions) {
        sessions.logout();
    }
}
