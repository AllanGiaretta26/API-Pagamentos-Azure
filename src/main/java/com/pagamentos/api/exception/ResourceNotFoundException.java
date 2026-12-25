package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends ApiException {
    public ResourceNotFoundException(String mensagem) {
        super(HttpStatus.NOT_FOUND, mensagem);
    }
}
