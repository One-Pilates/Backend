package com.onePilates.agendamento.model.enums;

/** Situação de uma aula que caiu dentro de uma ausência do professor. */
public enum StatusConflitoAusencia {
    /** Aguardando a secretaria ou o admin designar outro professor até o prazo. */
    PENDENTE,
    /** Outro professor foi designado. */
    SUBSTITUIDO,
    /** A aula foi cancelada (prazo vencido, aviso em cima da hora ou decisão da equipe). */
    CANCELADA,
    /** Deixou de haver conflito: a ausência foi removida ou a aula foi remarcada para fora dela. */
    RESOLVIDO
}
