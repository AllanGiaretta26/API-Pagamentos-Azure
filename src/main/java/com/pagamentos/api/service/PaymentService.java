package com.pagamentos.api.service;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;

import java.util.List;
import java.util.UUID;

public interface PaymentService {

    // Cria um novo pagamento
    Payment create(Payment payment);

    // Busca um pagamento pelo ID. Só o dono o enxerga; ADMIN enxerga todos
    Payment findById(UUID id, String merchantId, boolean admin);

    // Busca todos os pagamentos de um lojista
    List<Payment> findByMerchantId(String merchantId);

    // Busca pagamentos de um lojista filtrados por status
    List<Payment> findByMerchantIdAndStatus(String merchantId, PaymentStatus status);

    // Cancela um pagamento
    Payment cancel(UUID id, String merchantId, boolean admin);

    // Estorna um pagamento aprovado
    Payment refund(UUID id, String merchantId, boolean admin);
}