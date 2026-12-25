package com.pagamentos.api.service;

import com.pagamentos.api.entity.User;

import java.util.Optional;
import java.util.UUID;

public interface UserService {

    // Registra um novo usuário no sistema
    User register(User user);

    // Busca um usuário pelo username — usado na autenticação
    Optional<User> findByUsername(String username);

    // Busca um usuário pelo ID
    User findById(UUID id);
}