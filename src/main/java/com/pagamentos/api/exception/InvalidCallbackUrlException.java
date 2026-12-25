package com.pagamentos.api.exception;

public class InvalidCallbackUrlException extends RuntimeException {
    public InvalidCallbackUrlException() {
        // Mensagem única: não revela como o host foi resolvido
        super("callbackUrl deve ser uma URL HTTPS de um destino público");
    }
}
