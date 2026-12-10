package com.csitos.timetable.ocr;

import org.springframework.http.HttpStatus;

public class OcrProcessingException extends RuntimeException {
    private final HttpStatus status;

    public OcrProcessingException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public OcrProcessingException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
