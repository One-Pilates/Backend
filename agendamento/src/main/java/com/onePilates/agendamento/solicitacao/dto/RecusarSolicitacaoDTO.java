package com.onePilates.agendamento.solicitacao.dto;

import jakarta.validation.constraints.Size;

public record RecusarSolicitacaoDTO(@Size(max = 300, message = "O motivo pode ter até 300 caracteres") String motivo) {
}
