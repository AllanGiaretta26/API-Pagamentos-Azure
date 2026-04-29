package com.pagamentos.api.entity;

public enum PaymentStatus {

    // Pagamento criado, aguardando processamento
    PENDING,

    // Sendo processado pelo mock
    PROCESSING,

    // Aprovado com sucesso
    APPROVED,

    // Recusado (saldo insuficiente, cartão inválido, etc.)
    FAILED,

    // Cancelado antes do processamento
    CANCELLED,

    // Aprovado e depois estornado
    REFUNDED
}