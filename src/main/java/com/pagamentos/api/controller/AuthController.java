package com.pagamentos.api.controller;

import com.pagamentos.api.dto.request.LoginRequest;
import com.pagamentos.api.dto.request.RegisterRequest;
import com.pagamentos.api.dto.response.LoginResponse;
import com.pagamentos.api.entity.User;
import com.pagamentos.api.entity.UserRole;
import com.pagamentos.api.exception.AccountDisabledException;
import com.pagamentos.api.exception.InvalidCredentialsException;
import com.pagamentos.api.exception.ResourceNotFoundException;
import com.pagamentos.api.service.UserService;
import com.pagamentos.api.util.JwtUtil;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

// @RestController = combina @Controller + @ResponseBody
// Diz ao Spring que essa classe expõe endpoints REST
// e que os retornos devem ser convertidos em JSON automaticamente
@RestController

// @RequestMapping define o prefixo dos endpoints dessa classe
// Todos os endpoints aqui ficam em /auth/*
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    // Hash de uma senha aleatória, comparado quando o usuário não existe
    private final String hashFicticio;

    public AuthController(UserService userService, PasswordEncoder passwordEncoder, JwtUtil jwtUtil) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.hashFicticio = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // POST /auth/login
    // @Valid ativa as validações do LoginRequest (@NotBlank etc.)
    // @RequestBody pega o JSON do body e converte para o objeto Java
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        // Busca o usuário pelo username
        User user;
        try {
            user = userService.findByUsername(request.getUsername());
        } catch (ResourceNotFoundException e) {
            // Gasta o mesmo tempo do BCrypt: nem a resposta nem a demora revelam quem existe
            passwordEncoder.matches(request.getPassword(), hashFicticio);
            throw new InvalidCredentialsException();
        }

        // Verifica se a senha enviada bate com o hash guardado no banco
        // O BCrypt compara hashes — não dá pra "descriptografar" a senha
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException();
        }

        // Verifica se a conta está ativa
        if (!user.isActive()) {
            throw new AccountDisabledException();
        }

        // Gera o token JWT
        String token = jwtUtil.generateToken(user);

        // Monta a resposta usando o builder do Lombok
        LoginResponse response = LoginResponse.builder()
                .token(token)
                .username(user.getUsername())
                .role(user.getRole().name())
                .build();

        // ResponseEntity dá controle sobre o status HTTP
        // .ok() devolve 200 OK
        return ResponseEntity.ok(response);
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(@Valid @RequestBody RegisterRequest request) {
        User user = User.builder()
                .username(request.getUsername())
                .password(request.getPassword())
                .email(request.getEmail())
                // Cadastro público sempre cria MERCHANT; outras roles só por processo administrativo
                .role(UserRole.MERCHANT)
                .build();

        userService.register(user);

        return ResponseEntity.status(201).body("Usuário criado com sucesso!");
    }
}