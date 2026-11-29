package com.course.holdem.demo;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Profile("demo")
class DemoErrors {
    @ExceptionHandler(DemoException.class) ResponseEntity<?> known(DemoException error) {
        return ResponseEntity.status(error.status).body(DemoJson.error(error.code, error.getMessage()));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class) ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(DemoJson.error("VALIDATION_ERROR", "请求JSON格式不正确"));
    }
    @ExceptionHandler(NoResourceFoundException.class) ResponseEntity<?> absent() {
        return ResponseEntity.status(404).body(DemoJson.error("RESOURCE_NOT_FOUND", "此阶段未提供该入口"));
    }
    @ExceptionHandler(Exception.class) ResponseEntity<?> unexpected(Exception error) {
        return ResponseEntity.internalServerError().body(DemoJson.error("INTERNAL_ERROR", "服务暂时无法处理请求，请重试"));
    }
}
