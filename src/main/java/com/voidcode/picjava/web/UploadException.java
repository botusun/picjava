package com.voidcode.picjava.web;

import org.springframework.http.HttpStatus;

/** Upload failure returned to the XHR uploader as a plain-text error response. */
public class UploadException extends RuntimeException {

    private final HttpStatus status;

    public UploadException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
