package com.course.holdem.demo;

final class DemoException extends RuntimeException {
    final int status;
    final String code;
    DemoException(int status, String code, String message) { super(message); this.status = status; this.code = code; }
}
