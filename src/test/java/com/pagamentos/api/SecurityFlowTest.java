package com.pagamentos.api;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentMethod;
import com.pagamentos.api.entity.PaymentStatus;
import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import com.pagamentos.api.repository.PaymentRepository;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.service.WebhookSecretService;
import com.pagamentos.api.service.WebhookService;
import com.pagamentos.api.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Fluxos de autorização com a aplicação inteira e banco H2
@SpringBootTest
class SecurityFlowTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository users;
    @Autowired private PaymentRepository payments;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private WebhookSecretService secrets;

    @MockitoBean private WebhookService webhookService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        payments.deleteAll();
        users.deleteAll();
    }

    private User usuario(String nome, UserRole role) {
        return users.save(User.builder()
                .username(nome).password("hash").email(nome + "@email.com").role(role).build());
    }

    private ResultActions como(User user, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtUtil.generateToken(user)));
    }

    private ResultActions criar(User user, String chave, String corpo) throws Exception {
        MockHttpServletRequestBuilder request = post("/payments")
                .contentType(MediaType.APPLICATION_JSON).content(corpo);
        if (chave != null) {
            request.header("Idempotency-Key", chave);
        }
        return como(user, request);
    }

    private Payment pagamentoAprovado(User dono) {
        return payments.save(Payment.builder()
                .merchantId(dono.getUsername()).amount(new BigDecimal("10.00"))
                .paymentMethod(PaymentMethod.PIX).status(PaymentStatus.APPROVED).build());
    }

    private static final String CORPO = "{\"amount\": 10.00, \"paymentMethod\": \"PIX\"}";

    // S-001
    @Test
    void lojistaNaoAcessaPagamentoDeOutro() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        User b = usuario("b", UserRole.MERCHANT);
        String rota = "/payments/" + pagamentoAprovado(a).getId();

        como(b, get(rota)).andExpect(status().isNotFound());
        como(b, post(rota + "/cancel")).andExpect(status().isNotFound());
        como(b, post(rota + "/refund")).andExpect(status().isNotFound());

        como(a, get(rota)).andExpect(status().isOk());
        como(a, post(rota + "/refund")).andExpect(status().isOk());
    }

    @Test
    void adminAcessaPagamentoDeQualquerLojista() throws Exception {
        Payment pagamento = pagamentoAprovado(usuario("a", UserRole.MERCHANT));

        como(usuario("adm", UserRole.ADMIN), get("/payments/" + pagamento.getId()))
                .andExpect(status().isOk());
    }

    // S-003
    @Test
    void cadastroPublicoIgnoraRolePedida() throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"username\":\"x\",\"password\":\"senha123\",\"email\":\"x@email.com\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated());

        assertEquals(UserRole.MERCHANT, users.findByUsername("x").orElseThrow().getRole());
    }

    // S-004
    @Test
    void readOnlySoLe() throws Exception {
        User leitor = usuario("leitor", UserRole.READ_ONLY);
        String rota = "/payments/" + pagamentoAprovado(leitor).getId();

        como(leitor, get(rota)).andExpect(status().isOk());
        como(leitor, get("/payments")).andExpect(status().isOk());
        criar(leitor, null, CORPO).andExpect(status().isForbidden());
        como(leitor, post(rota + "/cancel")).andExpect(status().isForbidden());
        como(leitor, post(rota + "/refund")).andExpect(status().isForbidden());
        como(leitor, post("/webhook-secret")).andExpect(status().isForbidden());
    }

    // S-005
    @Test
    void callbackInternoOuSemHttpsERejeitado() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);

        for (String url : new String[]{"http://8.8.8.8/x", "https://127.0.0.1/x",
                "https://169.254.169.254/metadata", "https://localhost/x", "https://[::1]/x"}) {
            criar(a, null, "{\"amount\": 10, \"paymentMethod\": \"PIX\", \"callbackUrl\": \"" + url + "\"}")
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, payments.count());
    }

    // S-006
    @Test
    void chaveDeIdempotenciaEPorLojista() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        User b = usuario("b", UserRole.MERCHANT);

        criar(a, "pedido-1", CORPO).andExpect(status().isCreated());
        criar(a, "pedido-1", CORPO).andExpect(status().isCreated());
        criar(b, "pedido-1", CORPO).andExpect(status().isCreated());

        assertEquals(1, payments.findByMerchantId("a").size());
        assertEquals(1, payments.findByMerchantId("b").size());
    }

    @Test
    void mesmaChaveComCorpoDiferenteDaConflito() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);

        criar(a, "pedido-1", CORPO).andExpect(status().isCreated());
        criar(a, "pedido-1", "{\"amount\": 99.00, \"paymentMethod\": \"PIX\"}")
                .andExpect(status().isConflict());
    }

    // S-007
    @Test
    void estornosSimultaneosSoUmVence() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        User adm = usuario("adm", UserRole.ADMIN);
        int pedidos = 8;

        try (ExecutorService pool = Executors.newFixedThreadPool(pedidos)) {
            for (int rodada = 0; rodada < 10; rodada++) {
                String rota = "/payments/" + pagamentoAprovado(a).getId() + "/refund";
                CountDownLatch largada = new CountDownLatch(1);

                // Metade como lojista e metade como administrador: cada um usa uma consulta
                List<Future<Integer>> respostas = new ArrayList<>();
                for (int i = 0; i < pedidos; i++) {
                    User quem = i % 2 == 0 ? a : adm;
                    respostas.add(pool.submit(() -> {
                        largada.await();
                        return como(quem, post(rota)).andReturn().getResponse().getStatus();
                    }));
                }
                largada.countDown();

                List<Integer> status = new ArrayList<>();
                for (Future<Integer> resposta : respostas) {
                    status.add(resposta.get());
                }
                assertEquals(1, Collections.frequency(status, 200), "rodada " + rodada + ": " + status);
                assertEquals(pedidos - 1, Collections.frequency(status, 422), "rodada " + rodada + ": " + status);
            }
        }
    }

    // S-002
    @Test
    void segredoDeWebhookEPorLojistaERotacionavel() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        usuario("b", UserRole.MERCHANT);

        String segredoA = secrets.obter("a");
        assertEquals(64, segredoA.length());
        assertEquals(segredoA, secrets.obter("a"));
        assertNotEquals(segredoA, secrets.obter("b"));

        como(a, post("/webhook-secret")).andExpect(status().isOk());
        assertNotEquals(segredoA, secrets.obter("a"));
    }
}
