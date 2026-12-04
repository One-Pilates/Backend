package com.onePilates.agendamento.evidencia.dto;

import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.enums.OrigemDiagnostico;
import com.onePilates.agendamento.model.enums.RegiaoCorporal;

import java.time.LocalDateTime;

public record DiagnosticoResponseDTO(
        Long id,
        Long alunoId,
        String condicao,
        RegiaoCorporal regiaoCorporal,
        String descricao,
        OrigemDiagnostico origem,
        Boolean ativo,
        LocalDateTime dataRegistro,
        LocalDateTime dataAtualizacao,
        String registradoPor
) {
    public static DiagnosticoResponseDTO de(AlunoDiagnostico d) {
        return new DiagnosticoResponseDTO(
                d.getId(), d.getAluno().getId(), d.getCondicao(), d.getRegiaoCorporal(), d.getDescricao(),
                d.getOrigem(), d.getAtivo(), d.getDataRegistro(), d.getDataAtualizacao(),
                d.getRegistradoPor() == null ? null : d.getRegistradoPor().getNome());
    }
}
