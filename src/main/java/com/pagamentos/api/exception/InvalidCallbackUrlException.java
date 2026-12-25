package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidCallbackUrlException extends ApiException {
    public InvalidCallbackUrlException() {
        // Mensagem única: não revela como o host foi resolvido
        super(HttpStatus.BAD_REQUEST, "callbackUrl deve ser uma URL HTTPS de um destino público");
    }
}
