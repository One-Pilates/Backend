package com.onePilates.agendamento.ausencia.conflito.dto;

import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;

import java.time.LocalDateTime;

/** Alerta da aula na agenda e item da lista de pendências da secretaria. */
public record ConflitoAusenciaDTO(Long id, Long agendamentoId, Long professorAusenteId, String professorAusente,
                                  LocalDateTime dataHoraAula, String descricaoAula, LocalDateTime prazo,
                                  StatusConflitoAusencia status, String resolvidoPor, String desfecho) {

    public static ConflitoAusenciaDTO de(ConflitoAusencia c) {
        return new ConflitoAusenciaDTO(c.getId(), c.getAgendamentoId(), c.getProfessorAusenteId(),
                c.getProfessorAusenteNome(), c.getDataHoraAula(), c.getDescricaoAula(), c.getPrazo(), c.getStatus(),
                c.getResolvidoPor(), c.getDesfecho());
    }
}
