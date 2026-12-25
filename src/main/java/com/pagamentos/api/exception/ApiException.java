package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

// Erro previsto da API. A mensagem vai para o cliente: nunca inclua detalhe interno
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String mensagem) {
        super(mensagem);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
