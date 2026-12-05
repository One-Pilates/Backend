package com.onePilates.agendamento.solicitacao.dto;

import java.util.List;

/** Professores e salas livres no horário pedido; o primeiro de cada lista é a sugestão. */
public record OpcoesConfirmacaoDTO(List<ProfessorOpcaoDTO> professores, List<SalaOpcaoDTO> salas) {
}
