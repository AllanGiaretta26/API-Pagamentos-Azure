package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class PasswordTooLongException extends ApiException {
    public PasswordTooLongException() {
        super(HttpStatus.BAD_REQUEST, "Senha deve ter no máximo 72 bytes");
    }
}
