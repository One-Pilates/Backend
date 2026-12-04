package com.onePilates.agendamento.evidencia.dto;

import java.util.List;

public record PesquisaEvidenciaResponseDTO(
        StatusPesquisaEvidencia status,
        String mensagem,
        String termosUsados,
        Integer idade,
        List<String> grupos,
        String aviso,
        String resumoIA,
        List<EstudoEvidenciaDTO> estudos,
        List<SugestaoExercicioDTO> sugestoesExercicios
) {}
