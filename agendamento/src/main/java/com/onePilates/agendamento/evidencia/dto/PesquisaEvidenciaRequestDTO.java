package com.onePilates.agendamento.evidencia.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Pedido de pesquisa. Com alunoId, usa os diagnósticos ativos do aluno; complemento e tema
 * acrescentam texto livre (tema sozinho permite pesquisar sem aluno).
 */
public record PesquisaEvidenciaRequestDTO(
        Long alunoId,
        @Size(max = 500) String complemento,
        @Size(max = 500) String tema,
        List<String> grupos,
        Long especialidadeId,
        @Min(1) @Max(10) Integer limite
) {}
