package com.addavidia.platform;

import com.addavidia.platform.core.crypto.SecretUnavailableException;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.wechat.WechatApi;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(WechatApi.Unavailable.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    void wechatUnavailable() {
    }

    @ExceptionHandler(SecretUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    void secretUnavailable() {
    }

    @ExceptionHandler(InvalidInputException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    void invalidInput() {
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void notFound() {
    }

    @ExceptionHandler(StaleVersionException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail staleVersion() {
        var problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setProperty("code", "staleVersion");
        return problem;
    }

    @ExceptionHandler(ResourceConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    void conflict() {
    }
}
