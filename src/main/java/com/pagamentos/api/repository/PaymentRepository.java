package com.pagamentos.api.repository;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    // Busca todos os pagamentos de um lojista específico
    // SELECT * FROM payments WHERE merchant_id = ?
    List<Payment> findByMerchantId(String merchantId);

    // Busca pagamentos de um lojista filtrados por status
    // SELECT * FROM payments WHERE merchant_id = ? AND status = ?
    List<Payment> findByMerchantIdAndStatus(String merchantId, PaymentStatus status);

    // Busca um pagamento somente se pertencer ao lojista
    Optional<Payment> findByIdAndMerchantId(UUID id, String merchantId);

    // Busca por chave de idempotência — usado para evitar cobranças duplicadas
    // SELECT * FROM payments WHERE merchant_id = ? AND idempotency_key = ?
    Optional<Payment> findByMerchantIdAndIdempotencyKey(String merchantId, String idempotencyKey);
}