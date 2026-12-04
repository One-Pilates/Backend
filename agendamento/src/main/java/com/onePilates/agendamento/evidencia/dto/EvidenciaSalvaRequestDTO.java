package com.onePilates.agendamento.evidencia.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EvidenciaSalvaRequestDTO(
        @NotBlank @Size(max = 1000) String titulo,
        @NotBlank @Size(max = 500)
        @Pattern(regexp = "^https://(pubmed\\.ncbi\\.nlm\\.nih\\.gov|clinicaltrials\\.gov|www\\.clinicaltrials\\.gov)/.*",
                message = "Só links da PubMed ou do ClinicalTrials.gov")
        String link,
        @Size(max = 80) String tipoReferencia,
        Integer ano,
        @Size(max = 2000) String nota
) {}
