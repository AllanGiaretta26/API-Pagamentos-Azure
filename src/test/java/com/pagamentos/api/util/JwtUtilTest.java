package com.pagamentos.api.util;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil jwtUtil;

    // Usuário de teste reutilizado em todos os testes
    private User usuarioTeste;

    // @BeforeEach = roda antes de CADA teste
    // Garante que cada teste começa com um estado limpo
    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();

        // ReflectionTestUtils injeta valores em campos privados
        // sem precisar subir o Spring inteiro
        // É como se fosse o @Value("${app.jwt.secret}") funcionando nos testes
        ReflectionTestUtils.setField(jwtUtil, "secret",
                "ChaveSecretaParaTestesUnitariosComTamanhoSuficiente1234567890");
        ReflectionTestUtils.setField(jwtUtil, "expirationMs", 86400000L);

        usuarioTeste = User.builder()
                .id(UUID.randomUUID())
                .username("lojista_teste")
                .email("teste@email.com")
                .role(UserRole.MERCHANT)
                .build();
    }

    @Test
    void deveGerarTokenValido() {
        // Arrange — preparação (já feita no @BeforeEach)

        // Act — ação
        String token = jwtUtil.generateToken(usuarioTeste);

        // Assert — verificação
        assertNotNull(token, "Token não deve ser nulo");
        assertFalse(token.isBlank(), "Token não deve ser vazio");
        // JWT sempre tem 3 partes separadas por ponto
        assertEquals(3, token.split("\\.").length, "Token deve ter 3 partes");
    }

    @Test
    void deveExtrairUsernameCorretamente() {
        String token = jwtUtil.generateToken(usuarioTeste);

        String username = jwtUtil.extractUsername(token);

        assertEquals("lojista_teste", username, "Username extraído deve ser igual ao original");
    }

    @Test
    void deveExtrairRoleCorretamente() {
        String token = jwtUtil.generateToken(usuarioTeste);

        String role = jwtUtil.extractRole(token);

        assertEquals("MERCHANT", role, "Role extraída deve ser igual à original");
    }

    @Test
    void deveExtrairUserIdCorretamente() {
        String token = jwtUtil.generateToken(usuarioTeste);

        String userId = jwtUtil.extractUserId(token);

        assertEquals(usuarioTeste.getId().toString(), userId,
                "UserId extraído deve ser igual ao original");
    }

    @Test
    void tokenValidoDeveRetornarTrue() {
        String token = jwtUtil.generateToken(usuarioTeste);

        assertTrue(jwtUtil.isTokenValid(token), "Token recém gerado deve ser válido");
    }

    @Test
    void tokenInvalidoDeveRetornarFalse() {
        // Um token adulterado ou inválido deve retornar false
        String tokenInvalido = "token.invalido.qualquer";

        assertFalse(jwtUtil.isTokenValid(tokenInvalido), "Token inválido deve retornar false");
    }

    @Test
    void tokenExpiradoDeveRetornarFalse() {
        // Cria um JwtUtil com expiração de 0ms — token já nasce expirado
        JwtUtil jwtUtilExpirado = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtilExpirado, "secret",
                "ChaveSecretaParaTestesUnitariosComTamanhoSuficiente1234567890");
        ReflectionTestUtils.setField(jwtUtilExpirado, "expirationMs", 0L);

        String tokenExpirado = jwtUtilExpirado.generateToken(usuarioTeste);

        assertFalse(jwtUtilExpirado.isTokenValid(tokenExpirado),
                "Token expirado deve retornar false");
    }
}