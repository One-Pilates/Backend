package com.onePilates.agendamento.solicitacao.dto;

/** {@code AGENDADA}: o aluno já está na aula. {@code SOLICITADA}: o pedido foi para a secretaria. */
public record ResultadoSolicitacaoDTO(String tipo, String mensagem, Long agendamentoId,
                                      SolicitacaoAgendamentoDTO solicitacao) {

    public static final String AGENDADA = "AGENDADA";
    public static final String SOLICITADA = "SOLICITADA";
}
