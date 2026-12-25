package com.pagamentos.api.service.impl;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;
import com.pagamentos.api.exception.IdempotencyConflictException;
import com.pagamentos.api.exception.InvalidIdempotencyKeyException;
import com.pagamentos.api.exception.OperationNotAllowedException;
import com.pagamentos.api.exception.ResourceNotFoundException;
import com.pagamentos.api.repository.PaymentRepository;
import com.pagamentos.api.service.PaymentService;
import com.pagamentos.api.service.WebhookService;
import com.pagamentos.api.security.CallbackUrlPolicy;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    // Tamanho da coluna idempotency_key
    private static final int TAMANHO_MAXIMO_DA_CHAVE = 255;

    private final PaymentRepository paymentRepository;
    private final WebhookService webhookService;
    private final CallbackUrlPolicy callbackUrlPolicy;

    @Override
    public Payment create(Payment payment) {
        if (payment.getIdempotencyKey() == null) {
            return processPayment(payment);
        }
        if (payment.getIdempotencyKey().isBlank()) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key não pode ser vazia");
        }
        if (payment.getIdempotencyKey().length() > TAMANHO_MAXIMO_DA_CHAVE) {
            throw new InvalidIdempotencyKeyException(
                    "Idempotency-Key deve ter no máximo " + TAMANHO_MAXIMO_DA_CHAVE + " caracteres");
        }

        // Verifica se já existe um pagamento com a mesma chave de idempotência
        // Se sim, retorna o pagamento existente sem reprocessar
        Optional<Payment> existente = buscarPorChave(payment);
        if (existente.isPresent()) {
            return repetir(existente.get(), payment);
        }

        try {
            return processPayment(payment);
        } catch (DataIntegrityViolationException e) {
            // Outro pedido simultâneo gravou a mesma chave primeiro: vale o pagamento dele.
            // Se não há pagamento com a chave, o erro é outro
            return repetir(buscarPorChave(payment).orElseThrow(() -> e), payment);
        }
    }

    @Override
    public Payment findById(UUID id, String merchantId, boolean admin) {
        // Pagamento alheio responde como inexistente, para não revelar que existe
        return (admin ? paymentRepository.findById(id)
                      : paymentRepository.findByIdAndMerchantId(id, merchantId))
                .orElseThrow(() -> new ResourceNotFoundException("Pagamento não encontrado"));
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
    @Transactional
    public Payment cancel(UUID id, String merchantId, boolean admin) {
        Payment payment = buscarComTrava(id, merchantId, admin);

        // Só pode cancelar pagamentos que ainda estão pendentes
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new OperationNotAllowedException("Apenas pagamentos pendentes podem ser cancelados");
        }

        payment.setStatus(PaymentStatus.CANCELLED);
        return paymentRepository.save(payment);
    }

    @Override
    @Transactional
    public Payment refund(UUID id, String merchantId, boolean admin) {
        Payment payment = buscarComTrava(id, merchantId, admin);

        // Só pode estornar pagamentos aprovados
        if (payment.getStatus() != PaymentStatus.APPROVED) {
            throw new OperationNotAllowedException("Apenas pagamentos aprovados podem ser estornados");
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setProcessedAt(LocalDateTime.now());
        return paymentRepository.save(payment);
    }

    // Trava o pagamento até o fim da transação: sem isso, dois pedidos
    // simultâneos leem o mesmo status e os dois passam na conferência
    private Payment buscarComTrava(UUID id, String merchantId, boolean admin) {
        return (admin ? paymentRepository.findWithLockById(id)
                      : paymentRepository.findWithLockByIdAndMerchantId(id, merchantId))
                .orElseThrow(() -> new ResourceNotFoundException("Pagamento não encontrado"));
    }

    private Optional<Payment> buscarPorChave(Payment pedido) {
        return paymentRepository.findByMerchantIdAndIdempotencyKey(
                pedido.getMerchantId(), pedido.getIdempotencyKey());
    }

    // Mesma chave só devolve o pagamento original se o pedido for o mesmo
    private Payment repetir(Payment existente, Payment pedido) {
        boolean igual = existente.getAmount().compareTo(pedido.getAmount().setScale(2, RoundingMode.HALF_UP)) == 0
                && existente.getPaymentMethod() == pedido.getPaymentMethod()
                && Objects.equals(existente.getDescription(), pedido.getDescription())
                && Objects.equals(existente.getCallbackUrl(), pedido.getCallbackUrl());

        if (!igual) {
            throw new IdempotencyConflictException();
        }
        return existente;
    }

    // Método privado que simula o processamento do pagamento (mock)
    // Na vida real aqui chamaria uma API de banco ou operadora de cartão
    private Payment processPayment(Payment payment) {
        // Recusa destino inválido antes de gravar qualquer coisa
        if (payment.getCallbackUrl() != null && !payment.getCallbackUrl().isBlank()) {
            callbackUrlPolicy.validar(payment.getCallbackUrl());
        }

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