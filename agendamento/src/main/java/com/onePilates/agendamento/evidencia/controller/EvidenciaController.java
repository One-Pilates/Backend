package com.onePilates.agendamento.evidencia.controller;

import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.service.EvidenciaService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ia/evidencias")
public class EvidenciaController {

    private final EvidenciaService evidenciaService;
    private final UsuarioLogado usuarioLogado;

    public EvidenciaController(EvidenciaService evidenciaService, UsuarioLogado usuarioLogado) {
        this.evidenciaService = evidenciaService;
        this.usuarioLogado = usuarioLogado;
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'PROFESSOR')")
    @Operation(summary = "Pesquisa até 5 estudos (PubMed) da base de evidências para o diagnóstico do aluno ou um tema, "
            + "com resumo e sugestões de exercícios da IA")
    public ResponseEntity<PesquisaEvidenciaResponseDTO> pesquisar(@Valid @RequestBody PesquisaEvidenciaRequestDTO pedido,
                                                                  Authentication authentication) {
        return ResponseEntity.ok(evidenciaService.pesquisar(pedido, usuarioLogado.funcionario(authentication)));
    }
}
