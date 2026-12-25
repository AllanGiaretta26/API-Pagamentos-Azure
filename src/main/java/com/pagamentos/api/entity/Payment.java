package com.pagamentos.api.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "payments", uniqueConstraints = @UniqueConstraint(
        name = "uk_payments_owner_idempotency", columnNames = {"ownerId", "idempotencyKey"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    // ID da conta dona do pagamento: decide quem pode ver, cancelar e estornar (decisão 0004)
    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    // Username do lojista na criação, só para exibição: pode ser cadastrado de novo
    // por outra conta, então nunca use para conferir o dono
    @Column(nullable = false)
    private String merchantId;

    // BigDecimal é obrigatório para dinheiro!
    // Nunca use double ou float para valores monetários —
    // 0.1 + 0.2 em double pode dar 0.30000000000000004
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    // Moeda — ex: "BRL", "USD"
    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "BRL";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PaymentStatus status = PaymentStatus.PENDING;

    // Descrição opcional do lojista
    // Ex: "Pedido #1234 — Tênis Nike"
    @Column(length = 500)
    private String description;

    // URL para onde mandamos o webhook quando o pagamento for confirmado
    private String callbackUrl;

    // Chave de idempotência — evita cobranças duplicadas
    // Se a mesma chave chegar duas vezes, retornamos o resultado da primeira
    // A chave é única por conta (ver uniqueConstraints acima)
    private String idempotencyKey;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // Quando o pagamento foi efetivamente processado
    private LocalDateTime processedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}