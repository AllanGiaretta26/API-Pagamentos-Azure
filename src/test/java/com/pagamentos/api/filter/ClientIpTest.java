package com.pagamentos.api.filter;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// S-009: de onde vem o IP do cliente. Usa o servidor real, porque quem lê
// o X-Forwarded-For é o Tomcat. O cliente destes testes é 127.0.0.1
class ClientIpTest {

    private static HttpResponse<String> login(int porta, String rota, String encaminhadoPara) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + rota))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", encaminhadoPara)
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        try (HttpClient cliente = HttpClient.newHttpClient()) {
            return cliente.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
            "server.forward-headers-strategy=native",
            "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1"})
    class ProxyConfiavel {

        @Value("${local.server.port}") private int porta;

        @Test
        void cadaClienteTemSeuLimite() throws Exception {
            for (int i = 0; i < 10; i++) {
                assertEquals(400, login(porta, "/auth/login", "8.8.8.8").statusCode());
            }
            HttpResponse<String> barrada = login(porta, "/auth/login", "8.8.8.8");
            assertEquals(429, barrada.statusCode());
            assertTrue(barrada.body().contains("Limite de requisições excedido"), barrada.body());

            assertEquals(400, login(porta, "/auth/login", "9.9.9.9").statusCode());
        }

        // O cliente escreve um IP falso, e o proxy acrescenta o verdadeiro no fim
        @Test
        void ipEscritoPeloClienteEIgnorado() throws Exception {
            for (int i = 0; i < 10; i++) {
                assertEquals(400, login(porta, "/%61uth/login", "5.5.5." + i + ", 7.7.7.7").statusCode());
            }
            assertEquals(429, login(porta, "/auth/login", "5.5.5.99, 7.7.7.7").statusCode());
        }
    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
            "server.forward-headers-strategy=native",
            "server.tomcat.remoteip.internal-proxies=10\\.9\\.9\\.9"})
    class OrigemNaoConfiavel {

        @Value("${local.server.port}") private int porta;

        @Test
        void cabecalhoEIgnorado() throws Exception {
            for (int i = 0; i < 10; i++) {
                assertEquals(400, login(porta, "/auth/login", "8.8.8." + i).statusCode());
            }
            assertEquals(429, login(porta, "/auth/login", "8.8.8.99").statusCode());
        }
    }
}
