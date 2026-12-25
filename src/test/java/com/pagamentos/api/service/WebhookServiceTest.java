package com.pagamentos.api.service;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.security.CallbackUrlPolicy;
import org.apache.hc.client5.http.DnsResolver;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebhookServiceTest {

    @Test
    void assinaturaDependeDoSegredoEDoTimestamp() throws Exception {
        String base = WebhookService.gerarAssinatura("segredo-a", "100.{}");

        assertNotEquals(base, WebhookService.gerarAssinatura("segredo-b", "100.{}"));
        assertNotEquals(base, WebhookService.gerarAssinatura("segredo-a", "101.{}"));
    }

    // DNS rebinding: público na validação, interno na hora de conectar
    @Test
    void naoConectaQuandoDnsMudaParaEnderecoInterno() throws IOException {
        AtomicInteger consultas = new AtomicInteger();
        CallbackUrlPolicy policy = new CallbackUrlPolicy(new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                String ip = consultas.incrementAndGet() == 1 ? "8.8.8.8" : "127.0.0.1";
                return new InetAddress[]{InetAddress.getByName(ip)};
            }

            @Override
            public String resolveCanonicalHostname(String host) {
                return host;
            }
        });
        WebhookSecretService secrets = mock(WebhookSecretService.class);
        when(secrets.obter("a")).thenReturn("segredo");

        try (ServerSocket interno = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            interno.setSoTimeout(500);

            new WebhookService(secrets, policy).entregar(Payment.builder()
                    .merchantId("a")
                    .callbackUrl("https://rebind.test:" + interno.getLocalPort() + "/x")
                    .build());

            assertThrows(SocketTimeoutException.class, interno::accept);
        }
        assertTrue(consultas.get() > 1, "o cliente HTTP deve consultar o resolver validado");
    }
}
