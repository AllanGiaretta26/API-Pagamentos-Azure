package com.pagamentos.api.dto.request;

// O PostgreSQL não guarda o caractere nulo (U+0000) em texto e falha na consulta.
// Recusar na entrada dá um 400 claro em vez de um erro interno
final class SemCaractereNulo {

    static final String REGEX = "[^\\x00]*";
    static final String MENSAGEM = "Campo contém um caractere inválido";

    private SemCaractereNulo() {
    }
}
