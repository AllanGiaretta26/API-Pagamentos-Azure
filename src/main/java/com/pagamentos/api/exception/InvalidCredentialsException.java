package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ApiException {
    public InvalidCredentialsException() {
        // Mensagem única: não revela se o usuário existe
        super(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
    }
}
