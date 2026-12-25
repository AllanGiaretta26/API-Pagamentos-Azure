package com.pagamentos.api.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

// S-009: limites contra o servidor de verdade
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RateLimitHttpTest {

    @Value("${local.server.port}")
    private int porta;

    private final HttpClient cliente = HttpClient.newHttpClient();

    private HttpResponse<String> pedir(String metodo, String rota, int numero) throws Exception {
        return cliente.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + rota))
                .header("Content-Type", "application/json")
                // Sem proxy configurado, este header não pode dar um limite novo
                .header("X-Forwarded-For", "203.0.113." + numero)
                .method(metodo, HttpRequest.BodyPublishers.ofString("{}"))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void loginTemLimiteProprio() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertEquals(400, pedir("POST", i % 2 == 0 ? "/auth/login" : "/auth/register", i).statusCode());
        }

        HttpResponse<String> excedido = pedir("POST", "/auth/login", 11);
        assertEquals(429, excedido.statusCode());
        assertTrue(excedido.body().contains("Limite de requisições excedido"), excedido.body());
        // Outra grafia do mesmo caminho cai no mesmo limite
        assertEquals(429, pedir("POST", "/%61uth/login", 12).statusCode());

        // O resto da API segue pelo limite geral
        assertEquals(403, pedir("GET", "/payments", 13).statusCode());
    }
}
