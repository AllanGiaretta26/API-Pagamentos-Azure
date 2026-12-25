package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class AlreadyInUseException extends ApiException {
    public AlreadyInUseException(String mensagem) {
        super(HttpStatus.CONFLICT, mensagem);
    }
}
