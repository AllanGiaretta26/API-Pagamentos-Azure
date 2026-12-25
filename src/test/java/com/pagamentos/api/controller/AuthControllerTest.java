package com.pagamentos.api.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pagamentos.api.dto.request.LoginRequest;
import com.pagamentos.api.dto.request.RegisterRequest;
import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import com.pagamentos.api.service.UserService;
import com.pagamentos.api.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AuthControllerTest {

    // Injeta o contexto da aplicação para configurar o MockMvc manualmente
    @Autowired
    private WebApplicationContext context;

    private final ObjectMapper objectMapper = new ObjectMapper()
        .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JwtUtil jwtUtil;

    private MockMvc mockMvc;
    private User usuarioTeste;

    @BeforeEach
    void setUp() {
        // Configura o MockMvc com o Spring Security ativo
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        usuarioTeste = User.builder()
                .id(UUID.randomUUID())
                .username("lojista1")
                .email("lojista1@email.com")
                .role(UserRole.MERCHANT)
                .password("hash_da_senha")
                .active(true)
                .build();
    }

    @Test
    void deveRealizarLoginComSucesso() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("lojista1");
        request.setPassword("senha123");

        when(userService.findByUsername("lojista1")).thenReturn(usuarioTeste);
        when(passwordEncoder.matches("senha123", "hash_da_senha")).thenReturn(true);
        when(jwtUtil.generateToken(any(User.class))).thenReturn("token_fake");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token_fake"))
                .andExpect(jsonPath("$.username").value("lojista1"))
                .andExpect(jsonPath("$.role").value("MERCHANT"));
    }

    @Test
    void deveRetornar400QuandoUsernameVazio() throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername("");
        request.setPassword("senha123");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deveRegistrarUsuarioComSucesso() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("novo_lojista");
        request.setPassword("uma-senha-bem-longa");
        request.setEmail("novo@email.com");

        when(userService.register(any(User.class))).thenReturn(usuarioTeste);

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    @Test
    void deveRetornar400QuandoEmailInvalido() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("lojista");
        request.setPassword("uma-senha-bem-longa");
        request.setEmail("email-invalido");

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].campo").value("email"));
    }
}
