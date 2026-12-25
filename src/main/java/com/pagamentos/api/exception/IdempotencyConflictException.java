package com.pagamentos.api.exception;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException() {
        super("Idempotency-Key já usada com um pedido diferente");
    }
}
