package com.pagamentos.api.exception;

import com.pagamentos.api.dto.response.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.LocalDateTime;
import java.util.List;

// @RestControllerAdvice = intercepta exceções de todos os controllers
// Só a mensagem de ApiException chega ao cliente; o resto recebe texto fixo,
// porque a mensagem original pode trazer SQL, nomes de tabela ou de classe
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // Erros previstos da API: cada exceção traz o próprio status
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Object> handleApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(corpo(ex.getStatus(), ex.getMessage(), null));
    }

    // Qualquer exceção não prevista: o detalhe fica só no log
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleGenericException(Exception ex) {
        log.error("Erro não previsto", ex);
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).body(corpo(status, mensagemFixa(status), null));
    }

    // Captura erros de validação (@NotBlank, @NotNull, @Email, etc.)
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        // Coleta todos os campos inválidos e suas mensagens
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fe -> ErrorResponse.FieldError.builder()
                        .campo(fe.getField())
                        .mensagem(fe.getDefaultMessage())
                        .build())
                .toList();

        return ResponseEntity.badRequest().body(
                corpo(HttpStatus.BAD_REQUEST, "Erro de validação nos campos enviados", fieldErrors));
    }

    // Erros do Spring MVC (JSON inválido, UUID inválido, método errado, rota inexistente):
    // mantém o status, mas troca o corpo pelo formato da API
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {

        HttpStatus status = HttpStatus.valueOf(statusCode.value());
        if (status.is5xxServerError()) {
            log.error("Erro do framework", ex);
        }
        return ResponseEntity.status(status).headers(headers).body(corpo(status, mensagemFixa(status), null));
    }

    private static String mensagemFixa(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "Recurso não encontrado";
            case METHOD_NOT_ALLOWED -> "Método HTTP não permitido nesta rota";
            case UNSUPPORTED_MEDIA_TYPE -> "Content-Type não suportado; use application/json";
            default -> status.is5xxServerError()
                    ? "Ocorreu um erro interno. Tente novamente mais tarde."
                    : "Requisição inválida";
        };
    }

    private static ErrorResponse corpo(
            HttpStatus status, String mensagem, List<ErrorResponse.FieldError> fieldErrors) {
        return ErrorResponse.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(mensagem)
                .timestamp(LocalDateTime.now())
                .fieldErrors(fieldErrors)
                .build();
    }
}
