package com.voidcode.picjava.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(UploadException.class)
    public ResponseEntity<String> handleUpload(UploadException e) {
        return plainText(e.status(), e.getMessage());
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ModelAndView handleNotFound() {
        return notFoundPage();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public Object handleResponseStatus(ResponseStatusException e) {
        HttpStatus status = HttpStatus.valueOf(e.getStatusCode().value());
        if (status == HttpStatus.NOT_FOUND) {
            return notFoundPage();
        }
        if (status.is5xxServerError()) {
            log.error("server error status={}", status.value(), e);
            return serverErrorPage(status);
        }
        return plainText(status, e.getReason() != null ? e.getReason() : status.getReasonPhrase());
    }

    /**
     * Catch-all for exceptions no other handler claims. Framework exceptions
     * carrying their own status (400, 405, ...) are rethrown so Spring's
     * default resolvers keep producing the correct response.
     */
    @ExceptionHandler(Exception.class)
    public ModelAndView handleUnexpected(Exception e, HttpServletRequest request) throws Exception {
        if (e instanceof ErrorResponse) {
            throw e;
        }
        log.error("unhandled exception path={}", request.getRequestURI(), e);
        return serverErrorPage(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private static ModelAndView notFoundPage() {
        return errorPage("error/404", HttpStatus.NOT_FOUND);
    }

    private static ModelAndView serverErrorPage(HttpStatus status) {
        return errorPage("error/5xx", status);
    }

    private static ModelAndView errorPage(String view, HttpStatus status) {
        ModelAndView mav = new ModelAndView(view);
        mav.setStatus(status);
        return mav;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> handleMaxUploadSize() {
        return plainText(HttpStatus.PAYLOAD_TOO_LARGE, "File too large (max 32 MB)");
    }

    private static ResponseEntity<String> plainText(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.TEXT_PLAIN)
                .body(message);
    }
}
