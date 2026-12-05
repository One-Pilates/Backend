package com.onePilates.agendamento.pacote.controller;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.pacote.dto.CreditoEspecialidadeDTO;
import com.onePilates.agendamento.pacote.service.CreditoAulaService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Créditos de aula por especialidade: restantes, utilizados e agendados. A edição continua em PUT .../pacotes. */
@RestController
@RequestMapping("/api")
public class CreditoAulaController {

    private final CreditoAulaService creditoService;
    private final AlunoRepository alunoRepository;

    public CreditoAulaController(CreditoAulaService creditoService, AlunoRepository alunoRepository) {
        this.creditoService = creditoService;
        this.alunoRepository = alunoRepository;
    }

    @GetMapping("/alunos/{alunoId}/creditos")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Créditos do aluno em todas as especialidades (equipe)")
    public ResponseEntity<List<CreditoEspecialidadeDTO>> doAluno(@PathVariable Long alunoId) {
        return ResponseEntity.ok(creditoService.resumo(alunoId, false));
    }

    @GetMapping("/aluno/creditos")
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "Créditos do próprio aluno, só nas especialidades com saldo ou uso")
    public ResponseEntity<List<CreditoEspecialidadeDTO>> meus(Authentication authentication) {
        Long alunoId = alunoRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"))
                .getId();
        return ResponseEntity.ok(creditoService.resumo(alunoId, true));
    }
}
