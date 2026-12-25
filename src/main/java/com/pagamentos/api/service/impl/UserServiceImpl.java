package com.pagamentos.api.service.impl;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.exception.AlreadyInUseException;
import com.pagamentos.api.exception.PasswordTooLongException;
import com.pagamentos.api.exception.ResourceNotFoundException;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

// @Service diz ao Spring que essa classe é um componente de serviço
// O Spring cria uma instância dela automaticamente (isso é o tal do "bean")
@Service
// @RequiredArgsConstructor do Lombok gera um construtor com todos os campos
// marcados como "final" — é a forma mais limpa de fazer injeção de dependência
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public User register(User user) {
        // Verifica se o username já está em uso
        if (userRepository.existsByUsername(user.getUsername())) {
            throw new AlreadyInUseException("Username já está em uso");
        }
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new AlreadyInUseException("Email já está em uso");
        }

        // O BCrypt só aceita até 72 bytes; com acentos, são menos de 72 caracteres
        if (user.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new PasswordTooLongException();
        }

        // NUNCA salva a senha em texto puro — sempre como hash BCrypt
        // Ex: "senha123" vira "$2a$10$xn3LI/AjqicFYZFruSwve..."
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // Outro cadastro simultâneo gravou o mesmo username ou email primeiro
            throw new AlreadyInUseException("Username ou email já está em uso");
        }
    }

    @Override
    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
    }

    @Override
    public User findById(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
    }
}