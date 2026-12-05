package com.onePilates.agendamento.model.enums;

/** Andamento de um pedido de aula feito pelo aluno no app. */
public enum StatusSolicitacaoAgendamento {
    /** Esperando a secretaria; o crédito fica reservado. */
    PENDENTE,
    /** A secretaria confirmou e a aula foi criada. */
    CONFIRMADA,
    /** A secretaria recusou; o crédito reservado volta a ficar livre. */
    RECUSADA,
    /** O próprio aluno desistiu antes da resposta. */
    CANCELADA,
    /** O horário chegou sem resposta da secretaria. */
    EXPIRADA
}
