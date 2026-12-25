package com.pagamentos.api.exception;

import org.springframework.http.HttpStatus;

// O status atual do pagamento não permite a operação
public class OperationNotAllowedException extends ApiException {
    public OperationNotAllowedException(String mensagem) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, mensagem);
    }
}
