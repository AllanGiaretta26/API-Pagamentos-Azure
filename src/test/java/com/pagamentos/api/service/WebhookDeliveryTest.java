package com.pagamentos.api.service;

import com.jayway.jsonpath.JsonPath;
import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentMethod;
import com.pagamentos.api.security.CallbackUrlPolicy;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Comportamento do cliente HTTP contra um servidor local.
// A política de destino é afrouxada só aqui, para aceitar http em loopback.
class WebhookDeliveryTest {

    private static final InetAddress LOCAL = InetAddress.getLoopbackAddress();

    private static final class PoliticaLocal extends CallbackUrlPolicy {
        @Override
        public URI validar(String url) {
            return URI.create(url);
        }

        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            return new InetAddress[]{LOCAL};
        }
    }

    private static WebhookService servico(Duration limite) {
        WebhookSecretService secrets = mock(WebhookSecretService.class);
        when(secrets.obter("a")).thenReturn("segredo");
        return new WebhookService(secrets, new PoliticaLocal(), limite);
    }

    private static Payment pagamento(String url) {
        return Payment.builder().merchantId("a").callbackUrl(url).build();
    }

    // Servidor que responde um byte por vez, sempre dentro do timeout de leitura
    private static void gotejar(ServerSocket servidor, byte[] inicio) {
        Thread.ofVirtual().start(() -> {
            while (!servidor.isClosed()) {
                try {
                    Socket socket = servidor.accept();
                    Thread.ofVirtual().start(() -> {
                        try (socket; OutputStream saida = socket.getOutputStream()) {
                            saida.write(inicio);
                            for (int i = 0; i < 100; i++) {
                                saida.write('a');
                                saida.flush();
                                Thread.sleep(200);
                            }
                        } catch (IOException | InterruptedException ignored) {
                            // o cliente desistiu
                        }
                    });
                } catch (IOException fim) {
                    return;
                }
            }
        });
    }

    // 3 tentativas de 1 s mais 3 s de espera: bem abaixo de 12 s
    private static void terminaNoPrazo(String url) {
        assertTimeoutPreemptively(Duration.ofSeconds(12),
                () -> servico(Duration.ofSeconds(1)).entregar(pagamento(url)));
    }

    @Test
    void respostaGotejadaRespeitaOPrazoDaTentativa() throws IOException {
        try (ServerSocket servidor = new ServerSocket(0, 10, LOCAL)) {
            gotejar(servidor, "HTTP/1.1 200 OK\r\nX-Lento: ".getBytes());
            terminaNoPrazo("http://lento.test:" + servidor.getLocalPort() + "/x");
        }
    }

    @Test
    void handshakeTlsGotejadoRespeitaOPrazoDaTentativa() throws IOException {
        try (ServerSocket servidor = new ServerSocket(0, 10, LOCAL)) {
            // Cabeçalho de um registro TLS de 16 KB que nunca se completa
            gotejar(servidor, new byte[]{0x16, 0x03, 0x03, 0x40, 0x00});
            terminaNoPrazo("https://lento.test:" + servidor.getLocalPort() + "/x");
        }
    }

    @Test
    void cookieDeUmaEntregaNaoVaiParaAProxima() throws IOException {
        List<String> cookies = new CopyOnWriteArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(LOCAL, 0), 0);
        servidor.createContext("/x", troca -> {
            cookies.add(String.valueOf(troca.getRequestHeaders().getFirst("Cookie")));
            troca.getResponseHeaders().add("Set-Cookie", "sessao=1; Path=/");
            troca.sendResponseHeaders(200, -1);
            troca.close();
        });
        servidor.start();
        try {
            WebhookService servico = servico(Duration.ofSeconds(2));
            String url = "http://loja.test:" + servidor.getAddress().getPort() + "/x";

            servico.entregar(pagamento(url));
            servico.entregar(pagamento(url));

            assertEquals(List.of("null", "null"), cookies);
        } finally {
            servidor.stop(0);
        }
    }

    // S-010: o lojista recebe só os campos que a API também mostra
    @Test
    void corpoTemSoOsCamposPublicos() throws Exception {
        List<String> recebido = new CopyOnWriteArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(LOCAL, 0), 0);
        servidor.createContext("/x", troca -> {
            recebido.add(new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            recebido.add(troca.getRequestHeaders().getFirst("X-Webhook-Timestamp"));
            recebido.add(troca.getRequestHeaders().getFirst("X-Webhook-Signature"));
            troca.sendResponseHeaders(200, -1);
            troca.close();
        });
        servidor.start();
        try {
            UUID id = UUID.randomUUID();
            servico(Duration.ofSeconds(2)).entregar(Payment.builder()
                    .id(id).merchantId("a").amount(new BigDecimal("10.00")).paymentMethod(PaymentMethod.PIX)
                    .idempotencyKey("chave-interna")
                    .callbackUrl("http://loja.test:" + servidor.getAddress().getPort() + "/x")
                    .build());

            String corpo = recebido.get(0);
            Map<String, Object> campos = JsonPath.read(corpo, "$");
            assertEquals(Set.of("id", "merchantId", "amount", "currency", "paymentMethod",
                    "status", "description", "createdAt", "processedAt"), campos.keySet());
            assertEquals(id.toString(), campos.get("id"));
            assertEquals("sha256=" + WebhookService.gerarAssinatura("segredo", recebido.get(1) + "." + corpo),
                    recebido.get(2));
        } finally {
            servidor.stop(0);
        }
    }

    // Destino lento de um pagamento não pode deixar os outros na fila do pool
    @Test
    void entregasSimultaneasNaoEsperamUmasPelasOutras() throws Exception {
        int entregas = 30;
        CountDownLatch conectadas = new CountDownLatch(entregas);
        List<Socket> abertas = new ArrayList<>();
        try (ServerSocket servidor = new ServerSocket(0, 100, LOCAL)) {
            Thread.ofVirtual().start(() -> {
                try {
                    while (true) {
                        abertas.add(servidor.accept());
                        conectadas.countDown();
                    }
                } catch (IOException fim) {
                    // servidor fechado ao fim do teste
                }
            });
            WebhookService servico = servico(Duration.ofSeconds(8));
            String url = "http://parado.test:" + servidor.getLocalPort() + "/x";
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < entregas; i++) {
                threads.add(Thread.ofVirtual().start(() -> servico.entregar(pagamento(url))));
            }

            boolean todas = conectadas.await(6, TimeUnit.SECONDS);
            threads.forEach(Thread::interrupt);
            for (Socket socket : abertas) {
                socket.close();
            }
            assertTrue(todas, "conexões simultâneas: " + (entregas - conectadas.getCount()));
        }
    }

    // Quem cria o pagamento não espera o servidor do lojista
    @Test
    void enviarNaoEsperaODestinoResponder() throws Exception {
        try (ServerSocket parado = new ServerSocket(0, 10, LOCAL)) {
            parado.setSoTimeout(5000);
            WebhookService servico = servico(Duration.ofSeconds(1));
            String url = "http://parado.test:" + parado.getLocalPort() + "/x";

            assertTimeoutPreemptively(Duration.ofMillis(900), () -> servico.enviar(pagamento(url)));

            // e mesmo assim a entrega acontece
            parado.accept().close();
        }
    }

    // Ao desligar, a aplicação termina as entregas em andamento
    @Test
    void fecharEsperaAEntregaEmAndamento() throws IOException {
        List<Integer> respondidas = new CopyOnWriteArrayList<>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress(LOCAL, 0), 0);
        servidor.createContext("/x", troca -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respondidas.add(200);
            troca.sendResponseHeaders(200, -1);
            troca.close();
        });
        servidor.start();
        try {
            WebhookService servico = servico(Duration.ofSeconds(5));
            servico.enviar(pagamento("http://loja.test:" + servidor.getAddress().getPort() + "/x"));

            servico.fechar();

            assertEquals(List.of(200), respondidas);
        } finally {
            servidor.stop(0);
        }
    }
}
