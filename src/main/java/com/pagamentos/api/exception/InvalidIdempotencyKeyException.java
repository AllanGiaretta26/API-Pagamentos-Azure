package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidIdempotencyKeyException extends ApiException {
    public InvalidIdempotencyKeyException(String motivo) {
        super(HttpStatus.BAD_REQUEST, "Idempotency-Key " + motivo);
    }
}
