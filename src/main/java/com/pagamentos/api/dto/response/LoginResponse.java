package com.pagamentos.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// DTO devolvido para o cliente após login bem-sucedido
// O JSON de resposta vai ficar assim:
// {
//   "token": "eyJhbGciOiJIUzI1NiJ9...",
//   "type": "Bearer",
//   "username": "joao",
//   "role": "MERCHANT"
// }
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String token;

    // Tipo do token — sempre "Bearer" no padrão OAuth2/JWT
    @Builder.Default
    private String type = "Bearer";

    private String username;
    private String role;
}