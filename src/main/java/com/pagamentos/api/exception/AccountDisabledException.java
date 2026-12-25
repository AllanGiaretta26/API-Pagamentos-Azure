package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

public class AccountDisabledException extends ApiException {
    public AccountDisabledException() {
        super(HttpStatus.FORBIDDEN, "Usuário desativado");
    }
}
