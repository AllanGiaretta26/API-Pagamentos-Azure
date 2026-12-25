package com.pagamentos.api.repository;

import com.pagamentos.api.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    // O Spring Data JPA lê o nome do método e gera o SQL automaticamente:
    // SELECT * FROM users WHERE username = ?
    Optional<User> findByUsername(String username);

    // SELECT * FROM users WHERE email = ?
    Optional<User> findByEmail(String email);

    // SELECT COUNT(*) > 0 FROM users WHERE username = ?
    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    // Atualiza só a coluna do segredo
    @Transactional
    @Modifying
    @Query("update User u set u.webhookSecret = :secret where u.username = :username")
    int definirWebhookSecret(@Param("username") String username, @Param("secret") String secret);

    // Preenche apenas se ainda não houver segredo
    @Transactional
    @Modifying
    @Query("update User u set u.webhookSecret = :secret where u.username = :username and u.webhookSecret is null")
    int preencherWebhookSecret(@Param("username") String username, @Param("secret") String secret);
}