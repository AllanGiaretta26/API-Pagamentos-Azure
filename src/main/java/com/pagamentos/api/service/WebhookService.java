package com.pagamentos.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pagamentos.api.entity.Payment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;


import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;

// @Slf4j do Lombok gera automaticamente um logger:
// log.info(), log.error(), log.warn()...
// Muito mais limpo que instanciar Logger manualmente
@Slf4j
@Service
public class WebhookService {

    // Criamos o ObjectMapper diretamente em vez de injetar
    // porque o Spring Boot 4.x não o registra como bean automaticamente
    private final ObjectMapper objectMapper = new ObjectMapper()
        .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
        .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    // Chave secreta compartilhada com o lojista para assinar os webhooks
    // Em produção isso viria do Azure Key Vault
    private static final String WEBHOOK_SECRET = "webhook-secret-compartilhado-com-lojista";

    // Timeout e tentativas
    private static final int TIMEOUT_SECONDS = 5;
    private static final int MAX_RETRIES = 3;

    // Método principal — chama quando um pagamento muda de status
    public void enviar(Payment payment) {
        if (payment.getCallbackUrl() == null || payment.getCallbackUrl().isBlank()) {
            log.info("Pagamento {} sem callbackUrl — webhook não enviado", payment.getId());
            return;
        }

        try {
            // Converte o pagamento para JSON
            String payload = objectMapper.writeValueAsString(payment);

            // Gera a assinatura HMAC-SHA256 do payload
            String assinatura = gerarAssinatura(payload);

            // Tenta enviar com retries
            enviarComRetry(payment.getCallbackUrl(), payload, assinatura);

        } catch (Exception e) {
            log.error("Erro ao preparar webhook para pagamento {}: {}", payment.getId(), e.getMessage());
        }
    }

    // Tenta enviar o webhook até MAX_RETRIES vezes
    private void enviarComRetry(String url, String payload, String assinatura) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .build();

        for (int tentativa = 1; tentativa <= MAX_RETRIES; tentativa++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                        .header("Content-Type", "application/json")
                        // Enviamos a assinatura no header para o lojista verificar
                        .header("X-Webhook-Signature", "sha256=" + assinatura)
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .build();

                HttpResponse<String> response = client.send(request,
                        HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    log.info("Webhook enviado com sucesso para {} (tentativa {})", url, tentativa);
                    return;
                }

                log.warn("Webhook retornou status {} para {} (tentativa {})",
                        response.statusCode(), url, tentativa);

            } catch (Exception e) {
                log.error("Falha na tentativa {} de enviar webhook para {}: {}",
                        tentativa, url, e.getMessage());
            }

            // Espera antes de tentar novamente (backoff simples)
            if (tentativa < MAX_RETRIES) {
                try {
                    Thread.sleep(1000L * tentativa); // 1s, 2s, 3s...
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }

        log.error("Webhook falhou após {} tentativas para {}", MAX_RETRIES, url);
    }

    // Gera assinatura HMAC-SHA256 do payload
    private String gerarAssinatura(String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec keySpec = new SecretKeySpec(
                WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        mac.init(keySpec);
        byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));

        // Converte os bytes para string hexadecimal legível
        // Ex: [0x4a, 0x2f...] → "4a2f..."
        return HexFormat.of().formatHex(hash);
    }
}