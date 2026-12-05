package com.onePilates.agendamento.ausencia.conflito.dto;

import jakarta.validation.constraints.Size;

public record CancelarConflitoDTO(@Size(max = 200) String motivo) {
}
