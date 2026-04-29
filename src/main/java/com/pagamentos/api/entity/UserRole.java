package com.pagamentos.api.entity;

public enum UserRole {

    // Lojista — cria e consulta seus próprios pagamentos
    MERCHANT,

    // Acesso total — vê pagamentos de todos, pode cancelar qualquer um
    ADMIN,

    // Só leitura — não cria nem estorna nada
    READ_ONLY
}