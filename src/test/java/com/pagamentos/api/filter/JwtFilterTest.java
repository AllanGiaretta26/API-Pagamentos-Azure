package com.pagamentos.api.filter;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class JwtFilterTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository users;

    // 403 diria ao lojista que a conta perdeu o acesso, e ele não tentaria de novo
    @Test
    void bancoForaDoArResponde500ENao403() throws Exception {
        when(users.findByUsername("a")).thenThrow(new DataAccessResourceFailureException("host do banco"));
        String token = jwtUtil.generateToken(User.builder()
                .id(UUID.randomUUID()).username("a").role(UserRole.MERCHANT).build());

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/payments").header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message")
                        .value("Ocorreu um erro interno. Tente novamente mais tarde."));
    }
}
