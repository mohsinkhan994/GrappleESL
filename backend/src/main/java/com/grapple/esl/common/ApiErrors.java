package com.grapple.esl.common;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, String>> api(ApiException error) {
        return ResponseEntity.status(error.status()).body(Map.of("error", error.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, String>> conflict() {
        return ResponseEntity.status(409)
                .body(
                        Map.of(
                                "error",
                                "A record with the same name, identifier or API URL already exists."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException error) {
        return ResponseEntity.badRequest()
                .body(
                        Map.of(
                                "error",
                                error.getBindingResult().getFieldErrors().stream()
                                        .findFirst()
                                        .map(e -> e.getField() + ": " + e.getDefaultMessage())
                                        .orElse("Invalid request.")));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> tooBig() {
        return ResponseEntity.status(413)
                .body(Map.of("error", "CSV exceeds the 2 MB upload limit."));
    }
}
