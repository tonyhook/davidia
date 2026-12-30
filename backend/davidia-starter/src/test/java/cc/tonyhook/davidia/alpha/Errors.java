package cc.tonyhook.davidia.alpha;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class Errors {
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<String> invalid() {
        return ResponseEntity.unprocessableContent().body("alpha");
    }
}
