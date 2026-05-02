package com.pagamentos.api.service.impl;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;
import com.pagamentos.api.repository.PaymentRepository;
import com.pagamentos.api.service.PaymentService;
import com.pagamentos.api.service.WebhookService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final WebhookService webhookService;

    @Override
    public Payment create(Payment payment) {
        // Verifica se já existe um pagamento com a mesma chave de idempotência
        // Se sim, retorna o pagamento existente sem reprocessar
        if (payment.getIdempotencyKey() != null) {
            return paymentRepository
                    .findByIdempotencyKey(payment.getIdempotencyKey())
                    .orElseGet(() -> processPayment(payment));
        }

        return processPayment(payment);
    }

    @Override
    public Payment findById(UUID id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Pagamento não encontrado"));
    }

    @Override
    public List<Payment> findByMerchantId(String merchantId) {
        return paymentRepository.findByMerchantId(merchantId);
    }

    @Override
    public List<Payment> findByMerchantIdAndStatus(String merchantId, PaymentStatus status) {
        return paymentRepository.findByMerchantIdAndStatus(merchantId, status);
    }

    @Override
    public Payment cancel(UUID id) {
        Payment payment = findById(id);

        // Só pode cancelar pagamentos que ainda estão pendentes
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new RuntimeException("Apenas pagamentos pendentes podem ser cancelados");
        }

        payment.setStatus(PaymentStatus.CANCELLED);
        return paymentRepository.save(payment);
    }

    @Override
    public Payment refund(UUID id) {
        Payment payment = findById(id);

        // Só pode estornar pagamentos aprovados
        if (payment.getStatus() != PaymentStatus.APPROVED) {
            throw new RuntimeException("Apenas pagamentos aprovados podem ser estornados");
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setProcessedAt(LocalDateTime.now());
        return paymentRepository.save(payment);
    }

    // Método privado que simula o processamento do pagamento (mock)
    // Na vida real aqui chamaria uma API de banco ou operadora de cartão
    private Payment processPayment(Payment payment) {
        payment.setStatus(PaymentStatus.PROCESSING);
        paymentRepository.save(payment);

        // Simulação simples: 80% de chance de aprovar, 20% de falhar
        boolean aprovado = Math.random() > 0.2;

        payment.setStatus(aprovado ? PaymentStatus.APPROVED : PaymentStatus.FAILED);
        payment.setProcessedAt(LocalDateTime.now());

        Payment salvo = paymentRepository.save(payment);

        // Dispara o webhook após salvar o resultado
        webhookService.enviar(salvo);

        return salvo;
    }
}