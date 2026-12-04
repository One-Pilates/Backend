package com.onePilates.agendamento.evidencia.dto;

import com.onePilates.agendamento.model.enums.OrigemDiagnostico;
import com.onePilates.agendamento.model.enums.RegiaoCorporal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DiagnosticoRequestDTO(
        @NotBlank(message = "A condição é obrigatória") @Size(max = 200) String condicao,
        RegiaoCorporal regiaoCorporal,
        @Size(max = 4000) String descricao,
        OrigemDiagnostico origem,
        Boolean ativo
) {}
