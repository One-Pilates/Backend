package com.onePilates.agendamento.solicitacao.dto;

import java.util.List;

/** Especialidade em que o aluno ainda tem crédito livre (saldo menos os pedidos que esperam resposta). */
public record EspecialidadeSolicitavelDTO(Long especialidadeId, String especialidade, int creditosDisponiveis,
                                          List<ProfessorOpcaoDTO> professores) {
}
