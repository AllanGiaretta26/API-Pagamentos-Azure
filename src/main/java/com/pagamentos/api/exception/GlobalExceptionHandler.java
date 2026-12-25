package com.pagamentos.api.exception;

import com.pagamentos.api.dto.response.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.List;

// @RestControllerAdvice = intercepta exceções de todos os controllers
// É como um "filtro global de erros" — qualquer exceção não tratada
// cai aqui antes de chegar ao cliente
@RestControllerAdvice
public class GlobalExceptionHandler {

    // Captura RuntimeException — nosso "Pagamento não encontrado", etc.
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex) {

        // Determina o status HTTP baseado na mensagem
        HttpStatus status = resolveStatus(ex.getMessage());

        ErrorResponse error = ErrorResponse.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(ex.getMessage())
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.status(status).body(error);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return resposta(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(InvalidIdempotencyKeyException.class)
    public ResponseEntity<ErrorResponse> handleInvalidIdempotencyKey(InvalidIdempotencyKeyException ex) {
        return resposta(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(InvalidCallbackUrlException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCallbackUrl(InvalidCallbackUrlException ex) {
        return resposta(HttpStatus.BAD_REQUEST, ex.getMessage());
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

        ErrorResponse error = ErrorResponse.builder()
                .status(500)
                .error("Internal Server Error")
                .message("Ocorreu um erro interno. Tente novamente mais tarde.")
                .timestamp(LocalDateTime.now())
                .build();

        return ResponseEntity.internalServerError().body(error);
    }

    // Decide o status HTTP baseado na mensagem da exceção
    private HttpStatus resolveStatus(String message) {
        if (message == null) return HttpStatus.INTERNAL_SERVER_ERROR;

        if (message.contains("não encontrado")) return HttpStatus.NOT_FOUND;
        if (message.contains("já está em uso")) return HttpStatus.CONFLICT;
        if (message.contains("inválid")) return HttpStatus.UNAUTHORIZED;
        if (message.contains("desativado")) return HttpStatus.FORBIDDEN;
        if (message.contains("apenas") || message.contains("Apenas")) return HttpStatus.valueOf(422);

        return HttpStatus.BAD_REQUEST;
    }
}