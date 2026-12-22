package com.addavidia.platform.core.app;

import com.addavidia.platform.core.app.AppClient.Register;
import com.addavidia.platform.core.auth.RequireTenantRole;
import com.addavidia.platform.core.auth.TenantPlatformRole;
import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.crypto.SecretUnavailableException;
import com.addavidia.platform.core.wechat.WechatApi;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequireTenantRole(TenantPlatformRole.TENANT_ADMIN)
@RequestMapping("/api/tenants/{tenantId}/apps/{appId}/wechat-clients")
class WechatClientController extends AbstractAppManagementController {
    private final WechatClientService wechat;

    WechatClientController(WechatClientService wechat) {
        this.wechat = wechat;
    }

    record ReplaceSecret(String appSecret) {
        @Override
        public String toString() {
            return "ReplaceSecret[redacted]";
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AppClient register(
            TenantScope scope,
            @PathVariable long appId,
            @RequestBody Register input) {
        return wechat.register(scope, appId, input);
    }

    @PutMapping("/{clientId}/secret")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replace(
            TenantScope scope,
            @PathVariable long appId,
            @PathVariable long clientId,
            @RequestBody ReplaceSecret input) {
        wechat.replace(scope, appId, clientId, input.appSecret());
    }

    @ExceptionHandler(WechatApi.IpDenied.class)
    ProblemDetail ipDenied() {
        return ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @ExceptionHandler(WechatApi.Unavailable.class)
    ProblemDetail unavailable() {
        return ProblemDetail.forStatus(HttpStatus.BAD_GATEWAY);
    }

    @ExceptionHandler(SecretUnavailableException.class)
    ProblemDetail keyUnavailable() {
        return ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
