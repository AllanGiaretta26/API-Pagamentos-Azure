package com.pagamentos.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    // UUID é mais seguro que Integer auto-incrementado.
    // Com Integer, qualquer um pode tentar /users/1, /users/2...
    // Com UUID isso é praticamente impossível.
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    // unique = true garante que dois usuários nãotenham o mesmo username
    @Column(nullable = false, unique = true, length = 100)
    private String username;

    // NUNCA guardamos senha em texto puro — sempre como hash BCrypt
    // O Spring Security cuida disso para nós
    @Column(nullable = false)
    private String password;

    @Column(nullable = false, unique = true, length = 200)
    private String email;

    // @Enumerated(STRING) guarda o nome do enum como texto: "MERCHANT", "ADMIN"...
    // Evite ORDINAL (guardaria 0, 1, 2) — se reordenar o enum os dados ficam errados
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    // Segredo HMAC dos webhooks deste lojista
    @Column(length = 64)
    @JsonIgnore
    @ToString.Exclude
    private String webhookSecret;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // Chamado automaticamente pelo JPA antes de fazer INSERT no banco
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    // Chamado automaticamente pelo JPA antes de fazer UPDATE no banco
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}