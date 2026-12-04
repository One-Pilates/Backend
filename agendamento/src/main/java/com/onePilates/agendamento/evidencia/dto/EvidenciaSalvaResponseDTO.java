package com.onePilates.agendamento.evidencia.dto;

import com.onePilates.agendamento.model.AlunoEvidenciaSalva;

import java.time.LocalDateTime;

public record EvidenciaSalvaResponseDTO(
        Long id,
        Long alunoId,
        String titulo,
        String link,
        String tipoReferencia,
        Integer ano,
        String nota,
        String salvoPor,
        LocalDateTime salvoEm
) {
    public static EvidenciaSalvaResponseDTO de(AlunoEvidenciaSalva e) {
        return new EvidenciaSalvaResponseDTO(e.getId(), e.getAluno().getId(), e.getTitulo(), e.getLink(),
                e.getTipoReferencia(), e.getAno(), e.getNota(),
                e.getSalvoPor() == null ? null : e.getSalvoPor().getNome(), e.getSalvoEm());
    }
}
