package com.pagamentos.api.service;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.exception.ApiException;
import com.pagamentos.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class WebhookSecretService {

    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    // Segredo atual do lojista; é criado no primeiro uso
    public String obter(String username) {
        userRepository.preencherWebhookSecret(username, gerar());
        return userRepository.findByUsername(username)
                .map(User::getWebhookSecret)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Usuário não encontrado"));
    }

    // Troca o segredo; o anterior deixa de valer imediatamente
    public String rotacionar(String username) {
        String novo = gerar();
        if (userRepository.definirWebhookSecret(username, novo) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Usuário não encontrado");
        }
        return novo;
    }

    private String gerar() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
