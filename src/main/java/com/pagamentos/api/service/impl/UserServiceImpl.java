package com.pagamentos.api.service.impl;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.exception.ApiException;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

// @Service diz ao Spring que essa classe é um componente de serviço
// O Spring cria uma instância dela automaticamente (isso é o tal do "bean")
@Service
// @RequiredArgsConstructor do Lombok gera um construtor com todos os campos
// marcados como "final" — é a forma mais limpa de fazer injeção de dependência
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    // Limite do BCrypt, em bytes: um acento ocupa dois
    private static final int MAX_BYTES_SENHA = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public User register(User user) {
        if (user.getPassword().getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_SENHA) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Senha deve ter no máximo 72 bytes");
        }

        // Verifica se o username já está em uso
        if (userRepository.existsByUsername(user.getUsername())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username já está em uso");
        }
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "Email já está em uso");
        }

        // NUNCA salva a senha em texto puro — sempre como hash BCrypt
        // Ex: "senha123" vira "$2a$10$xn3LI/AjqicFYZFruSwve..."
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        return userRepository.save(user);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    @Override
    public User findById(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Usuário não encontrado"));
    }
}