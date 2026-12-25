package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class IdempotencyConflictException extends ApiException {
    public IdempotencyConflictException() {
        super(HttpStatus.CONFLICT, "Idempotency-Key já usada com um pedido diferente");
    }
}
