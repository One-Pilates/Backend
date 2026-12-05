package com.onePilates.agendamento.anexo.dto;

import com.onePilates.agendamento.model.AnexoDiagnostico;

import java.time.LocalDateTime;

public record AnexoDiagnosticoDTO(Long id, Long diagnosticoId, String nome, String tipo, Long tamanho,
                                  LocalDateTime criadoEm, String criadoPor) {
    public static AnexoDiagnosticoDTO de(AnexoDiagnostico a) {
        return new AnexoDiagnosticoDTO(a.getId(), a.getDiagnosticoId(), a.getNomeOriginal(), a.getTipoConteudo(),
                a.getTamanho(), a.getCriadoEm(), a.getCriadoPor());
    }
}
