package com.pagamentos.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pagamentos.api.dto.response.PaymentResponse;
import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.security.CallbackUrlPolicy;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;


import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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

    // Timeout e tentativas
    private static final int TIMEOUT_SECONDS = 5;
    private static final int MAX_RETRIES = 3;

    // Entregas ao mesmo tempo; acima disso, quem chamou faz a própria entrega
    private static final int MAX_ENTREGAS = 200;

    // Ao desligar: cobre as 3 tentativas de 5 s mais as esperas de 1 s e 2 s
    private static final int ESPERA_AO_FECHAR_SEGUNDOS = 20;

    private final WebhookSecretService secretService;
    private final CallbackUrlPolicy urlPolicy;
    private final Duration limite;

    // Interrompe a tentativa que passar do prazo total
    private final ScheduledExecutorService relogio =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());

    // Sem fila: cada entrega tem sua thread, e um destino lento não atrasa os outros
    private final ThreadPoolExecutor entregas = new ThreadPoolExecutor(
            0, MAX_ENTREGAS, 30, TimeUnit.SECONDS, new SynchronousQueue<>(),
            Thread.ofPlatform().daemon().name("webhook-", 0).factory(),
            new ThreadPoolExecutor.CallerRunsPolicy());

    @Autowired
    public WebhookService(WebhookSecretService secretService, CallbackUrlPolicy urlPolicy) {
        this(secretService, urlPolicy, Duration.ofSeconds(TIMEOUT_SECONDS));
    }

    WebhookService(WebhookSecretService secretService, CallbackUrlPolicy urlPolicy, Duration limite) {
        this.secretService = secretService;
        this.urlPolicy = urlPolicy;
        this.limite = limite;
    }

    // Um cliente por entrega: nenhum lojista espera conexão nem recebe estado de outro
    private CloseableHttpClient novoCliente() {
        Timeout timeout = Timeout.of(limite);
        // Sem redirect (poderia apontar para a rede interna) e com o DNS validado
        return HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(urlPolicy)
                        .setDefaultConnectionConfig(ConnectionConfig.custom()
                                .setConnectTimeout(timeout)
                                .setSocketTimeout(timeout)
                                .build())
                        .build())
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setResponseTimeout(timeout)
                        .build())
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .build();
    }

    @PreDestroy
    void fechar() {
        entregas.shutdown();
        try {
            if (!entregas.awaitTermination(ESPERA_AO_FECHAR_SEGUNDOS, TimeUnit.SECONDS)) {
                log.error("Desligando com {} webhooks ainda em entrega", entregas.getActiveCount());
                entregas.shutdownNow();
            }
        } catch (InterruptedException e) {
            entregas.shutdownNow();
            Thread.currentThread().interrupt();
        }
        relogio.shutdownNow();
    }

    // Método principal — chama quando um pagamento muda de status
    // Entrega em segundo plano: a requisição não espera o servidor do lojista
    public void enviar(Payment payment) {
        entregas.execute(() -> entregar(payment));
    }

    // Entrega completa, com as tentativas, na thread de quem chama
    void entregar(Payment payment) {
        if (payment.getCallbackUrl() == null || payment.getCallbackUrl().isBlank()) {
            log.info("Pagamento {} sem callbackUrl — webhook não enviado", payment.getId());
            return;
        }

        try {
            // Mesmo corpo de GET /payments/{id}: a entidade tem campos internos (decisão 0003)
            String payload = objectMapper.writeValueAsString(PaymentResponse.from(payment));

            URI destino = urlPolicy.validar(payment.getCallbackUrl());

            // O timestamp entra na assinatura para o lojista recusar repetições
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String assinatura = gerarAssinatura(
                    secretService.obter(payment.getMerchantId()), timestamp + "." + payload);

            // Tenta enviar com retries
            enviarComRetry(destino, payload, timestamp, assinatura);

        } catch (Exception e) {
            log.error("Erro ao preparar webhook para pagamento {}: {}", payment.getId(), e.getMessage());
        }
    }

    // Tenta enviar o webhook até MAX_RETRIES vezes
    private void enviarComRetry(URI url, String payload, String timestamp, String assinatura) {
        for (int tentativa = 1; tentativa <= MAX_RETRIES; tentativa++) {
            AtomicInteger recebido = new AtomicInteger();
            ScheduledFuture<?> prazo = null;
            try (CloseableHttpClient client = novoCliente()) {
                HttpPost request = new HttpPost(url);
                // Enviamos a assinatura no header para o lojista verificar
                request.setHeader("X-Webhook-Timestamp", timestamp);
                request.setHeader("X-Webhook-Signature", "sha256=" + assinatura);
                request.setEntity(new StringEntity(payload, ContentType.APPLICATION_JSON));

                prazo = relogio.schedule(() -> {
                    request.cancel();
                }, limite.toMillis(), TimeUnit.MILLISECONDS);

                client.execute(request, response -> {
                    recebido.set(response.getCode());
                    return null;
                });
                int status = recebido.get();

                if (status >= 200 && status < 300) {
                    log.info("Webhook enviado com sucesso para {} (tentativa {})", url, tentativa);
                    return;
                }

                log.warn("Webhook retornou status {} para {} (tentativa {})", status, url, tentativa);

            } catch (Exception e) {
                // Status 2xx já recebido: o lojista tem o aviso, não reenviar
                if (recebido.get() >= 200 && recebido.get() < 300) {
                    return;
                }
                log.error("Falha na tentativa {} de enviar webhook para {}: {}",
                        tentativa, url, e.getMessage());
            } finally {
                if (prazo != null) {
                    prazo.cancel(false);
                }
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

    // Gera assinatura HMAC-SHA256
    static String gerarAssinatura(String secret, String conteudo) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec keySpec = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        mac.init(keySpec);
        byte[] hash = mac.doFinal(conteudo.getBytes(StandardCharsets.UTF_8));

        // Converte os bytes para string hexadecimal legível
        // Ex: [0x4a, 0x2f...] → "4a2f..."
        return HexFormat.of().formatHex(hash);
    }
}