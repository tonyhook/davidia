package com.addavidia.platform.core.app;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

abstract class AbstractAppManagementController {
    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicate() {
        return ProblemDetail.forStatus(HttpStatus.CONFLICT);
    }
}
