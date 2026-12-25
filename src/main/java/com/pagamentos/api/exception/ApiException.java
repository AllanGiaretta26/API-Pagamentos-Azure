package com.pagamentos.api.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

// Erro previsto pela API: a mensagem vai para o cliente como está.
// Qualquer outra exceção responde com um texto fixo (ver GlobalExceptionHandler)
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
