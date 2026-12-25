package com.pagamentos.api.filter;

import com.github.benmanes.caffeine.cache.Ticker;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// S-009: limites por IP e memória do filtro
class RateLimitFilterTest {

    private final AtomicLong agora = new AtomicLong();
    private final RateLimitFilter filtro = new RateLimitFilter((Ticker) agora::get, 50);

    private MockHttpServletResponse chamar(String ip, String rota) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", rota);
        request.setRemoteAddr(ip);
        MockHttpServletResponse resposta = new MockHttpServletResponse();
        filtro.doFilter(request, resposta, new MockFilterChain());
        return resposta;
    }

    private void aceitas(int quantas, String ip, String rota) throws Exception {
        for (int i = 0; i < quantas; i++) {
            assertEquals(200, chamar(ip, rota).getStatus(), rota + " chamada " + (i + 1));
        }
    }

    @Test
    void autenticacaoTemLimiteProprio() throws Exception {
        // Login e cadastro dividem o mesmo limite
        aceitas(5, "1.1.1.1", "/auth/login");
        aceitas(5, "1.1.1.1", "/auth/register");

        MockHttpServletResponse barrada = chamar("1.1.1.1", "/auth/login");
        assertEquals(429, barrada.getStatus());
        assertEquals(429, JsonPath.<Integer>read(barrada.getContentAsString(), "$.status"));
        assertNotNull(JsonPath.<Object>read(barrada.getContentAsString(), "$.timestamp"));

        // As outras rotas e os outros clientes seguem liberados
        aceitas(1, "1.1.1.1", "/payments");
        aceitas(1, "2.2.2.2", "/auth/login");
    }

    @Test
    void rotaCodificadaTambemConta() throws Exception {
        aceitas(10, "1.1.1.1", "/%61uth/login");

        assertEquals(429, chamar("1.1.1.1", "/auth/login").getStatus());
    }

    @Test
    void demaisRotasAceitam60PorMinuto() throws Exception {
        aceitas(60, "1.1.1.1", "/payments");

        assertEquals(429, chamar("1.1.1.1", "/payments").getStatus());
    }

    @Test
    void clientesParadosSaemDaMemoria() throws Exception {
        aceitas(1, "1.1.1.1", "/payments");
        aceitas(1, "2.2.2.2", "/payments");
        assertEquals(2, filtro.clientesGuardados());

        agora.addAndGet(Duration.ofMinutes(3).toNanos());

        assertEquals(0, filtro.clientesGuardados());
    }

    @Test
    void memoriaTemLimiteMesmoComMuitosClientes() throws Exception {
        for (int i = 0; i < 1000; i++) {
            chamar("10.0." + i / 256 + "." + i % 256, "/payments");
        }

        assertTrue(filtro.clientesGuardados() <= 50, "guardados: " + filtro.clientesGuardados());
    }
}
