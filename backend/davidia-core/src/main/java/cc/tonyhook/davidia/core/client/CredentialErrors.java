package cc.tonyhook.davidia.core.client;

import cc.tonyhook.davidia.core.crypto.SecretUnavailableException;
import cc.tonyhook.davidia.wechat.WechatException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class CredentialErrors {
    @ExceptionHandler({SecretUnavailableException.class, WechatException.class})
    ProblemDetail unavailable(RuntimeException error) {
        var problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setProperty("code",
                error instanceof SecretUnavailableException
                        ? "secretUnavailable"
                        : "wechatUnavailable");
        return problem;
    }
}
