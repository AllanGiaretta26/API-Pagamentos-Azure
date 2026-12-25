package com.pagamentos.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "Username é obrigatório")
    @Pattern(regexp = SemCaractereNulo.REGEX, message = SemCaractereNulo.MENSAGEM)
    @Size(max = 100, message = "Username deve ter no máximo 100 caracteres")
    private String username;

    @NotBlank(message = "Senha é obrigatória")
    // O máximo é em bytes e fica no UserServiceImpl
    @Size(min = 15, message = "Senha deve ter no mínimo 15 caracteres")
    private String password;

    @NotBlank(message = "Email é obrigatório")
    @Email(message = "Email inválido")
    @Pattern(regexp = SemCaractereNulo.REGEX, message = SemCaractereNulo.MENSAGEM)
    @Size(max = 200, message = "Email deve ter no máximo 200 caracteres")
    private String email;
}