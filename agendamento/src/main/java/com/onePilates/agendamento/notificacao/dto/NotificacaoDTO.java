package com.onePilates.agendamento.notificacao.dto;

import com.onePilates.agendamento.model.Notificacao;
import com.onePilates.agendamento.model.enums.TipoNotificacao;

import java.time.LocalDateTime;

public record NotificacaoDTO(Long id, TipoNotificacao tipo, String titulo, String mensagem, Long agendamentoId,
                             boolean lida, LocalDateTime criadaEm) {

    public static NotificacaoDTO de(Notificacao n) {
        return new NotificacaoDTO(n.getId(), n.getTipo(), n.getTitulo(), n.getMensagem(), n.getAgendamentoId(),
                n.isLida(), n.getCriadaEm());
    }
}
