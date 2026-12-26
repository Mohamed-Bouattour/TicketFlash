package com.ticketflash.gateway;

import java.io.IOException;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Service arrete ou injoignable : 503 clair au lieu d'une erreur 500. */
@RestControllerAdvice
public class ServiceUnavailableHandler {

    @ExceptionHandler({IOException.class, TimeoutException.class})
    public ProblemDetail handle(Exception e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Ce service est momentanement indisponible, reessayez plus tard");
        problem.setTitle("Service indisponible");
        return problem;
    }
}
