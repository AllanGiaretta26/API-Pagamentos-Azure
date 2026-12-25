package com.pagamentos.api;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.mock.web.MockHttpServletResponse;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

    private interface Pedido<T> {
        T fazer(int numero) throws Exception;
    }

    // Dispara todos os pedidos juntos e devolve as respostas
    private static <T> List<T> aoMesmoTempo(int pedidos, Pedido<T> pedido) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(pedidos)) {
            List<Future<T>> futuros = new ArrayList<>();
            for (int i = 0; i < pedidos; i++) {
                int numero = i;
                futuros.add(pool.submit(() -> {
                    largada.await();
                    return pedido.fazer(numero);
                }));
            }
            largada.countDown();

            List<T> respostas = new ArrayList<>();
            for (Future<T> futuro : futuros) {
                respostas.add(futuro.get());
            }
            return respostas;
        }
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

    @Test
    void chaveVaziaERecusada() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);

        for (String chave : new String[]{"", "   "}) {
            criar(a, chave, CORPO).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Idempotency-Key não pode ser vazia"));
        }
        assertEquals(0, payments.count());
    }

    @Test
    void pedidosSimultaneosComAMesmaChaveRecebemOMesmoPagamento() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        int rodadas = 10;

        for (int rodada = 0; rodada < rodadas; rodada++) {
            String chave = "pedido-" + rodada;

            List<String> respostas = aoMesmoTempo(8, i -> {
                MockHttpServletResponse resposta = criar(a, chave, CORPO).andReturn().getResponse();
                return resposta.getStatus() == 201
                        ? JsonPath.read(resposta.getContentAsString(), "$.id")
                        : resposta.getStatus() + " " + resposta.getContentAsString();
            });

            String id = payments.findByMerchantIdAndIdempotencyKey("a", chave).orElseThrow().getId().toString();
            assertEquals(Collections.nCopies(8, id), respostas, "rodada " + rodada);
        }
        assertEquals(rodadas, payments.count());
        verify(webhookService, times(rodadas)).enviar(any());
    }

    // S-007
    @Test
    void estornosSimultaneosSoUmVence() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);
        User adm = usuario("adm", UserRole.ADMIN);
        int pedidos = 8;

        for (int rodada = 0; rodada < 10; rodada++) {
            String rota = "/payments/" + pagamentoAprovado(a).getId() + "/refund";

            // Metade como lojista e metade como administrador: cada um usa uma consulta
            List<Integer> status = aoMesmoTempo(pedidos, i ->
                    como(i % 2 == 0 ? a : adm, post(rota)).andReturn().getResponse().getStatus());

            assertEquals(1, Collections.frequency(status, 200), "rodada " + rodada + ": " + status);
            assertEquals(pedidos - 1, Collections.frequency(status, 422), "rodada " + rodada + ": " + status);
        }
    }

    // S-008
    @Test
    void loginNaoRevelaSeOUsuarioExiste() throws Exception {
        cadastrar("loja", "senha123", "loja@email.com").andExpect(status().isCreated());

        entrar("loja", "senha123").andExpect(status().isOk());
        entrar("loja", "outra-senha").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciais inválidas"));
        entrar("ninguem", "outra-senha").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciais inválidas"));
        // Acima do limite do BCrypt: é só uma senha errada
        entrar("loja", "x".repeat(100)).andExpect(status().isUnauthorized());
    }

    @Test
    void errosNaoExpoemOBancoNemOFramework() throws Exception {
        User a = usuario("a", UserRole.MERCHANT);

        semDetalheInterno(criar(a, "x".repeat(256), CORPO), 400);
        semDetalheInterno(criar(a, null, pagamentoCom("description", "x".repeat(501))), 400);
        semDetalheInterno(criar(a, null, pagamentoCom("callbackUrl", "https://8.8.8.8/" + "x".repeat(255))), 400);
        semDetalheInterno(criar(a, null, "{\"amount\": 10.005, \"paymentMethod\": \"PIX\"}"), 400);
        semDetalheInterno(criar(a, null, "{\"amount\": 1e20, \"paymentMethod\": \"PIX\"}"), 400);
        semDetalheInterno(criar(a, null, "{\"amount\": 10, \"paymentMethod\": \"CHEQUE\"}"), 400);
        semDetalheInterno(criar(a, null, "{"), 400);
        assertEquals(0, payments.count());

        semDetalheInterno(cadastrar("b", "senha123", "a@email.com"), 409);
        semDetalheInterno(cadastrar("a", "senha123", "b@email.com"), 409);
        semDetalheInterno(cadastrar("x".repeat(101), "senha123", "b@email.com"), 400);
        assertEquals(1, users.count());

        semDetalheInterno(como(a, get("/payments/nao-e-uuid")), 400);
        semDetalheInterno(como(a, get("/payments?status=XYZ")), 400);
        semDetalheInterno(como(a, get("/nao-existe")), 404);
        semDetalheInterno(como(a, get("/webhook-secret")), 405);
    }

    @Test
    void cadastrosSimultaneosSoUmVence() throws Exception {
        List<Integer> status = aoMesmoTempo(4, i -> semDetalheInterno(
                cadastrar("igual", "senha123", "igual@email.com"), null));

        assertEquals(1, Collections.frequency(status, 201), status.toString());
        assertEquals(3, Collections.frequency(status, 409), status.toString());
    }

    // S-009
    @Test
    void senhaForaDoTamanhoERecusada() throws Exception {
        semDetalheInterno(cadastrar("b", "1234567", "b@email.com"), 400);
        // 40 letras, mas 80 bytes: o BCrypt aceita até 72 bytes
        semDetalheInterno(cadastrar("b", "é".repeat(40), "b@email.com"), 400);
        assertEquals(0, users.count());
        cadastrar("b", "é".repeat(36), "b@email.com").andExpect(status().isCreated());
    }

    // S-011
    @Test
    void contaDesativadaOuRebaixadaPerdeOAcessoNaHora() throws Exception {
        User a = usuario("a", UserRole.ADMIN);
        String token = "Bearer " + jwtUtil.generateToken(a);
        criar(a, null, CORPO).andExpect(status().isCreated());

        a.setRole(UserRole.READ_ONLY);
        a = users.save(a);
        mockMvc.perform(get("/payments").header("Authorization", token)).andExpect(status().isOk());
        mockMvc.perform(post("/webhook-secret").header("Authorization", token)).andExpect(status().isForbidden());

        a.setActive(false);
        users.save(a);
        mockMvc.perform(get("/payments").header("Authorization", token)).andExpect(status().isForbidden());
    }

    private ResultActions cadastrar(String nome, String senha, String email) throws Exception {
        return mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                "{\"username\":\"" + nome + "\",\"password\":\"" + senha + "\",\"email\":\"" + email + "\"}"));
    }

    private ResultActions entrar(String nome, String senha) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(
                "{\"username\":\"" + nome + "\",\"password\":\"" + senha + "\"}"));
    }

    private static String pagamentoCom(String campo, String valor) {
        return "{\"amount\": 10, \"paymentMethod\": \"PIX\", \"" + campo + "\": \"" + valor + "\"}";
    }

    // Confere o status (se informado) e que a mensagem não traz texto do banco nem de classe
    private static int semDetalheInterno(ResultActions acao, Integer esperado) throws Exception {
        MockHttpServletResponse resposta = acao.andReturn().getResponse();
        String corpo = resposta.getContentAsString();
        if (esperado != null) {
            assertEquals(esperado, resposta.getStatus(), corpo);
        }
        for (String detalhe : new String[]{"SQL", "statement", "constraint", "java.", "com.pagamentos", "parse"}) {
            assertFalse(corpo.contains(detalhe), corpo);
        }
        return resposta.getStatus();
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
