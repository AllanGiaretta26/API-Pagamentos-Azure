package com.pagamentos.api.repository;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    // Iguais às duas buscas por ID, mas travam a linha até o fim da transação
    // SELECT * FROM payments WHERE id = ? FOR UPDATE
    // Quem chega depois espera e já lê o status novo
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockByIdAndMerchantId(UUID id, String merchantId);

    // Busca por chave de idempotência — usado para evitar cobranças duplicadas
    // SELECT * FROM payments WHERE merchant_id = ? AND idempotency_key = ?
    Optional<Payment> findByMerchantIdAndIdempotencyKey(String merchantId, String idempotencyKey);
}