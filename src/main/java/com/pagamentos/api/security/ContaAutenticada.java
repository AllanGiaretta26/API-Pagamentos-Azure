package com.pagamentos.api.security;

import org.springframework.security.core.AuthenticatedPrincipal;

import java.util.UUID;

// Quem está logado na requisição. O id identifica a conta; o username pode
// mudar ou ser cadastrado de novo depois que a conta é apagada
public record ContaAutenticada(UUID id, String username) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return username;
    }
}
