package com.pagamentos.api.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

// Formato padrão de erro da API
// Toda resposta de erro vai seguir esse modelo:
// {
//   "status": 404,
//   "error": "Not Found",
//   "message": "Pagamento não encontrado",
//   "timestamp": "2026-04-30T16:00:00"
// }
@Data
@Builder
public class ErrorResponse {

    private int status;
    private String error;
    private String message;
    private LocalDateTime timestamp;

    // Para erros de validação — lista os campos inválidos
    // Ex: [{ "campo": "amount", "mensagem": "Valor é obrigatório" }]
    private List<FieldError> fieldErrors;

    @Data
    @Builder
    public static class FieldError {
        private String campo;
        private String mensagem;
    }
}