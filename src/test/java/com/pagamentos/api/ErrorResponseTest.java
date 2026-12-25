package com.pagamentos.api;

import com.jayway.jsonpath.JsonPath;
import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import com.pagamentos.api.repository.PaymentRepository;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.service.WebhookService;
import com.pagamentos.api.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

// S-008: o que a API responde quando algo dá errado
@SpringBootTest
class ErrorResponseTest {

    private static final String SENHA = "uma-senha-bem-longa";

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository users;
    @Autowired private PaymentRepository payments;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private WebhookService webhookService;

    private MockMvc mockMvc;
    private User lojista;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        payments.deleteAll();
        users.deleteAll();
        lojista = users.save(User.builder().username("a").password(encoder.encode(SENHA))
                .email("a@email.com").role(UserRole.MERCHANT).build());
    }

    private MockHttpServletResponse enviar(MockHttpServletRequestBuilder request, String corpo) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse autenticado(MockHttpServletRequestBuilder request, String corpo) throws Exception {
        return enviar(request.header("Authorization", "Bearer " + jwtUtil.generateToken(lojista)), corpo);
    }

    private static String texto(MockHttpServletResponse resposta) {
        return new String(resposta.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    // Confere status, formato e mensagem
    private static void erro(int status, String mensagem, MockHttpServletResponse resposta) {
        String corpo = texto(resposta);
        assertEquals(status, resposta.getStatus(), corpo);
        assertEquals(status, JsonPath.<Integer>read(corpo, "$.status"));
        assertEquals(mensagem, JsonPath.<String>read(corpo, "$.message"));
        assertNotNull(JsonPath.<Object>read(corpo, "$.timestamp"));
    }

    private static void campoInvalido(String campo, MockHttpServletResponse resposta) {
        assertEquals(400, resposta.getStatus(), texto(resposta));
        assertEquals(List.of(campo), JsonPath.<List<String>>read(texto(resposta), "$.fieldErrors[*].campo"));
    }

    private static String cadastro(String username, String senha, String email) {
        return "{\"username\":\"%s\",\"password\":\"%s\",\"email\":\"%s\"}".formatted(username, senha, email);
    }

    private static String login(String username, String senha) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, senha);
    }

    private static Map<String, Object> semTimestamp(MockHttpServletResponse resposta) {
        Map<String, Object> corpo = JsonPath.read(texto(resposta), "$");
        corpo.remove("timestamp");
        return corpo;
    }

    @Test
    void loginNaoRevelaSeOUsuarioExiste() throws Exception {
        MockHttpServletResponse senhaErrada = enviar(post("/auth/login"), login("a", "errada"));
        MockHttpServletResponse inexistente = enviar(post("/auth/login"), login("ninguem", "errada"));

        erro(401, "Credenciais inválidas", senhaErrada);
        assertEquals(401, inexistente.getStatus());
        assertEquals(semTimestamp(senhaErrada), semTimestamp(inexistente));
        assertEquals(200, enviar(post("/auth/login"), login("a", SENHA)).getStatus());
    }

    @Test
    void contaDesativadaSoEReveladaComASenhaCerta() throws Exception {
        lojista.setActive(false);
        users.save(lojista);

        erro(401, "Credenciais inválidas", enviar(post("/auth/login"), login("a", "errada")));
        erro(403, "Usuário desativado", enviar(post("/auth/login"), login("a", SENHA)));
    }

    @Test
    void cadastroRepetidoDaConflitoSemDetalheDoBanco() throws Exception {
        erro(409, "Username já está em uso",
                enviar(post("/auth/register"), cadastro("a", SENHA, "outro@email.com")));
        erro(409, "Email já está em uso",
                enviar(post("/auth/register"), cadastro("b", SENHA, "a@email.com")));
    }

    @Test
    void cadastrosSimultaneosComOMesmoEmailSoUmVence() throws Exception {
        int pedidos = 8;
        for (int rodada = 0; rodada < 5; rodada++) {
            String email = "novo" + rodada + "@email.com";
            String prefixo = "u" + rodada + "-";
            CountDownLatch largada = new CountDownLatch(1);
            List<Integer> status = new ArrayList<>();
            try (ExecutorService pool = Executors.newFixedThreadPool(pedidos)) {
                List<Future<MockHttpServletResponse>> futuros = new ArrayList<>();
                for (int i = 0; i < pedidos; i++) {
                    String corpo = cadastro(prefixo + i, SENHA, email);
                    futuros.add(pool.submit(() -> {
                        largada.await();
                        return enviar(post("/auth/register"), corpo);
                    }));
                }
                largada.countDown();
                for (Future<MockHttpServletResponse> futuro : futuros) {
                    MockHttpServletResponse resposta = futuro.get();
                    status.add(resposta.getStatus());
                    if (resposta.getStatus() != 201) {
                        String mensagem = JsonPath.read(texto(resposta), "$.message");
                        assertTrue(mensagem.endsWith("já está em uso"), mensagem);
                    }
                }
            }
            assertEquals(1, Collections.frequency(status, 201), status.toString());
            assertEquals(pedidos - 1, Collections.frequency(status, 409), status.toString());
        }
    }

    @Test
    void camposAcimaDoLimiteDao400() throws Exception {
        campoInvalido("username", enviar(post("/auth/register"), cadastro("x".repeat(101), SENHA, "x@email.com")));
        String dominio = ("d".repeat(60) + ".").repeat(4) + "com";
        campoInvalido("email", enviar(post("/auth/register"), cadastro("x", SENHA, "x@" + dominio)));

        String pagamento = "{\"amount\":%s,\"paymentMethod\":\"PIX\",\"%s\":\"%s\"}";
        campoInvalido("description", autenticado(post("/payments"),
                pagamento.formatted("10", "description", "x".repeat(501))));
        campoInvalido("callbackUrl", autenticado(post("/payments"),
                pagamento.formatted("10", "callbackUrl", "https://8.8.8.8/" + "x".repeat(255))));
        campoInvalido("amount", autenticado(post("/payments"), pagamento.formatted("10.999", "description", "x")));
        campoInvalido("amount", autenticado(post("/payments"),
                pagamento.formatted("1" + "0".repeat(17), "description", "x")));
        erro(400, "Idempotency-Key deve ter no máximo 255 caracteres", autenticado(
                post("/payments").header("Idempotency-Key", "x".repeat(256)),
                pagamento.formatted("10", "description", "x")));

        assertEquals(0, payments.count());
        assertEquals(1, users.count());
    }

    @Test
    void valoresNoLimiteSaoAceitos() throws Exception {
        String corpo = "{\"amount\":%s,\"paymentMethod\":\"PIX\",\"description\":\"%s\"}"
                .formatted("9".repeat(17) + ".99", "x".repeat(500));

        assertEquals(201, autenticado(
                post("/payments").header("Idempotency-Key", "x".repeat(255)), corpo).getStatus());
    }

    // Zeros à direita não mudam o valor
    @Test
    void zerosADireitaNoValorSaoAceitos() throws Exception {
        for (String valor : new String[]{"150.0000", "150.000", "150.1000"}) {
            MockHttpServletResponse resposta = autenticado(post("/payments"),
                    "{\"amount\":%s,\"paymentMethod\":\"PIX\"}".formatted(valor));
            assertEquals(201, resposta.getStatus(), valor + ": " + texto(resposta));
        }
        MockHttpServletResponse resposta = autenticado(post("/payments"),
                "{\"amount\":100.000,\"paymentMethod\":\"PIX\"}");
        assertTrue(texto(resposta).contains("\"amount\":100.00,"), texto(resposta));
    }

    // O PostgreSQL recusa o caractere nulo em texto (o H2 destes testes aceita)
    @Test
    void caractereNuloDa400() throws Exception {
        campoInvalido("username", enviar(post("/auth/login"), login("a\\u0000", SENHA)));
        campoInvalido("username", enviar(post("/auth/register"), cadastro("x\\u0000", SENHA, "x@email.com")));
        assertEquals(400, enviar(post("/auth/register"), cadastro("x", SENHA, "x\\u0000@email.com")).getStatus());
        campoInvalido("description", autenticado(post("/payments"),
                "{\"amount\":10,\"paymentMethod\":\"PIX\",\"description\":\"a\\u0000\"}"));
        assertEquals(400, autenticado(post("/payments"),
                "{\"amount\":10,\"paymentMethod\":\"PIX\",\"callbackUrl\":\"https://8.8.8.8/\\u0000\"}").getStatus());
    }

    // O limite do BCrypt é em bytes: "é" ocupa dois
    @Test
    void senhaAcimaDe72BytesDa400() throws Exception {
        erro(400, "Senha deve ter no máximo 72 bytes",
                enviar(post("/auth/register"), cadastro("x", "é".repeat(37), "x@email.com")));
        assertEquals(201, enviar(post("/auth/register"),
                cadastro("x", "é".repeat(36), "x@email.com")).getStatus());
    }

    // S-009: o mínimo vale para cadastros novos; contas antigas continuam entrando
    @Test
    void senhaCurtaSoERecusadaNoCadastro() throws Exception {
        campoInvalido("password", enviar(post("/auth/register"), cadastro("x", "x".repeat(14), "x@email.com")));
        assertEquals(201, enviar(post("/auth/register"),
                cadastro("x", "x".repeat(15), "x@email.com")).getStatus());

        lojista.setPassword(encoder.encode("curta"));
        users.save(lojista);
        assertEquals(200, enviar(post("/auth/login"), login("a", "curta")).getStatus());
    }

    @Test
    void errosDoFrameworkTemMensagemFixa() throws Exception {
        erro(400, "Requisição inválida", autenticado(post("/payments"), "{\"amount\": abc"));
        erro(400, "Requisição inválida", autenticado(post("/payments"),
                "{\"amount\":10,\"paymentMethod\":\"BOLETO\"}"));
        erro(400, "Requisição inválida", autenticado(get("/payments/nao-e-uuid"), ""));
        erro(404, "Recurso não encontrado", autenticado(get("/nao-existe"), ""));

        MockHttpServletResponse metodo = autenticado(put("/payments"), "{}");
        erro(405, "Método HTTP não permitido nesta rota", metodo);
        assertNotNull(metodo.getHeader("Allow"));
    }

    @Test
    void erroInesperadoNaoExpoeAMensagem() throws Exception {
        doThrow(new IllegalStateException("tabela users, credencial inválida")).when(webhookService).enviar(any());

        erro(500, "Ocorreu um erro interno. Tente novamente mais tarde.",
                autenticado(post("/payments"), "{\"amount\":10,\"paymentMethod\":\"PIX\"}"));
    }
}
