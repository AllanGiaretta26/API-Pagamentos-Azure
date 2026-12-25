package com.pagamentos.api.exception;

import com.pagamentos.api.dto.response.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.List;

// @RestControllerAdvice = intercepta exceções de todos os controllers
// É como um "filtro global de erros" — qualquer exceção não tratada
// cai aqui antes de chegar ao cliente
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // Erros previstos: cada um traz o próprio status e uma mensagem feita para o cliente
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        return resposta(ex.getStatus(), ex.getMessage());
    }

    // JSON que não dá para ler ou parâmetro com o tipo errado
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleRequisicaoIlegivel(Exception ex) {
        return resposta(HttpStatus.BAD_REQUEST, "Requisição com formato ou valor não aceito");
    }

    // O banco recusou a gravação. O texto dele traz SQL e dados: não vai para o cliente nem para o log
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleBancoRecusou(DataIntegrityViolationException ex) {
        if (ex.getCause() instanceof ConstraintViolationException restricao) {
            log.warn("Gravação recusada pela restrição {}", restricao.getConstraintName());
            return resposta(HttpStatus.CONFLICT, "Os dados enviados conflitam com um registro existente");
        }
        log.warn("Gravação recusada pelo banco: {}", ex.getClass().getSimpleName());
        return resposta(HttpStatus.BAD_REQUEST, "Os dados enviados não foram aceitos");
    }

    private ResponseEntity<ErrorResponse> resposta(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).body(ErrorResponse.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(mensagem)
                .timestamp(LocalDateTime.now())
                .build());
    }

    // Captura erros de validação (@NotBlank, @NotNull, @Email, etc.)
    // Quando o @Valid falha, o Spring lança essa exceção
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex) {

        // Coleta todos os campos inválidos e suas mensagens
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fe -> ErrorResponse.FieldError.builder()
                        .campo(fe.getField())
                        .mensagem(fe.getDefaultMessage())
                        .build())
                .toList();

        ErrorResponse error = ErrorResponse.builder()
                .status(400)
                .error("Bad Request")
                .message("Erro de validação nos campos enviados")
                .timestamp(LocalDateTime.now())
                .fieldErrors(fieldErrors)
                .build();

        return ResponseEntity.badRequest().body(error);
    }

    // Captura qualquer outra exceção não prevista
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex) {

        // Erros do próprio Spring (rota inexistente, método não permitido...) já trazem o status
        if (ex instanceof org.springframework.web.ErrorResponse doSpring) {
            HttpStatus status = HttpStatus.valueOf(doSpring.getStatusCode().value());
            return ResponseEntity.status(status).headers(doSpring.getHeaders())
                    .body(resposta(status, status.getReasonPhrase()).getBody());
        }

        log.error("Erro não previsto", ex);
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocorreu um erro interno. Tente novamente mais tarde.");
    }
}
