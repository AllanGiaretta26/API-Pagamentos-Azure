package com.pagamentos.api.controller;

import com.pagamentos.api.security.ContaAutenticada;
import com.pagamentos.api.service.WebhookSecretService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class WebhookSecretController {

    private final WebhookSecretService webhookSecretService;

    // Gera um novo segredo para o lojista autenticado e o devolve
    @PostMapping("/webhook-secret")
    public Map<String, String> rotacionar(@AuthenticationPrincipal ContaAutenticada conta) {
        return Map.of("secret", webhookSecretService.rotacionar(conta.username()));
    }
}
