package com.onePilates.agendamento.ausencia.conflito.dto;

import com.onePilates.agendamento.model.HistoricoAula;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;

import java.time.LocalDateTime;

public record HistoricoAulaDTO(Long id, AcaoHistoricoAula acao, String autor, String detalhe, LocalDateTime registradoEm) {

    public static HistoricoAulaDTO de(HistoricoAula h) {
        return new HistoricoAulaDTO(h.getId(), h.getAcao(), h.getAutor(), h.getDetalhe(), h.getRegistradoEm());
    }
}
