package com.pagamentos.api.dto.response;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentMethod;
import com.pagamentos.api.entity.PaymentStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class PaymentResponse {

    private UUID id;
    private String merchantId;
    private BigDecimal amount;
    private String currency;
    private PaymentMethod paymentMethod;
    private PaymentStatus status;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime processedAt;

    // Método estático que converte uma entidade Payment em PaymentResponse
    // Isso evita expor a entidade diretamente — boa prática de segurança
    public static PaymentResponse from(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .merchantId(payment.getMerchantId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .paymentMethod(payment.getPaymentMethod())
                .status(payment.getStatus())
                .description(payment.getDescription())
                .createdAt(payment.getCreatedAt())
                .processedAt(payment.getProcessedAt())
                .build();
    }
}