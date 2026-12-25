package com.pagamentos.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

// DTO que representa os dados de login enviados pelo cliente
// Quando o lojista manda POST /auth/login, o JSON do body vem nesse formato:
// { "username": "joao", "password": "senha123" }
@Data
public class LoginRequest {

    // @NotBlank garante que o campo não venha nulo, vazio ou só com espaços
    // Se vier inválido, o Spring devolve 400 Bad Request automaticamente
    @NotBlank(message = "Username é obrigatório")
    @Pattern(regexp = SemCaractereNulo.REGEX, message = SemCaractereNulo.MENSAGEM)
    private String username;

    @NotBlank(message = "Senha é obrigatória")
    private String password;
}