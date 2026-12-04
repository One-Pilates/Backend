package com.onePilates.agendamento.evidencia.controller;

import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.evidencia.dto.DiagnosticoRequestDTO;
import com.onePilates.agendamento.evidencia.dto.DiagnosticoResponseDTO;
import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaResponseDTO;
import com.onePilates.agendamento.evidencia.service.DiagnosticoService;
import com.onePilates.agendamento.evidencia.service.EvidenciaSalvaService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Diagnósticos e evidências salvas na ficha do aluno. Dados sensíveis: o acesso é conferido no serviço. */
@RestController
@RequestMapping("/api/alunos/{alunoId}")
public class AlunoSaudeController {

    private final DiagnosticoService diagnosticoService;
    private final EvidenciaSalvaService evidenciaSalvaService;
    private final UsuarioLogado usuarioLogado;

    public AlunoSaudeController(DiagnosticoService diagnosticoService, EvidenciaSalvaService evidenciaSalvaService,
                                UsuarioLogado usuarioLogado) {
        this.diagnosticoService = diagnosticoService;
        this.evidenciaSalvaService = evidenciaSalvaService;
        this.usuarioLogado = usuarioLogado;
    }

    @GetMapping("/diagnosticos")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    @Operation(summary = "Lista os diagnósticos do aluno (professor: só alunos que tem ou teve em aula)")
    public ResponseEntity<List<DiagnosticoResponseDTO>> listarDiagnosticos(@PathVariable Long alunoId, Authentication auth) {
        return ResponseEntity.ok(diagnosticoService.listar(alunoId, usuarioLogado.funcionario(auth)));
    }

    @PostMapping("/diagnosticos")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    public ResponseEntity<DiagnosticoResponseDTO> criarDiagnostico(@PathVariable Long alunoId,
                                                                   @Valid @RequestBody DiagnosticoRequestDTO dto,
                                                                   Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(diagnosticoService.criar(alunoId, dto, usuarioLogado.funcionario(auth)));
    }

    @PatchMapping("/diagnosticos/{diagnosticoId}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    public ResponseEntity<DiagnosticoResponseDTO> atualizarDiagnostico(@PathVariable Long alunoId,
                                                                       @PathVariable Long diagnosticoId,
                                                                       @Valid @RequestBody DiagnosticoRequestDTO dto,
                                                                       Authentication auth) {
        return ResponseEntity.ok(diagnosticoService.atualizar(alunoId, diagnosticoId, dto, usuarioLogado.funcionario(auth)));
    }

    @DeleteMapping("/diagnosticos/{diagnosticoId}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    public ResponseEntity<Void> excluirDiagnostico(@PathVariable Long alunoId, @PathVariable Long diagnosticoId,
                                                   Authentication auth) {
        diagnosticoService.excluir(alunoId, diagnosticoId, usuarioLogado.funcionario(auth));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/evidencias")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'PROFESSOR')")
    @Operation(summary = "Lista os estudos salvos na ficha do aluno")
    public ResponseEntity<List<EvidenciaSalvaResponseDTO>> listarEvidencias(@PathVariable Long alunoId, Authentication auth) {
        return ResponseEntity.ok(evidenciaSalvaService.listar(alunoId, usuarioLogado.funcionario(auth)));
    }

    @PostMapping("/evidencias")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'PROFESSOR')")
    public ResponseEntity<EvidenciaSalvaResponseDTO> salvarEvidencia(@PathVariable Long alunoId,
                                                                     @Valid @RequestBody EvidenciaSalvaRequestDTO dto,
                                                                     Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evidenciaSalvaService.salvar(alunoId, dto, usuarioLogado.funcionario(auth)));
    }

    @DeleteMapping("/evidencias/{evidenciaId}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'PROFESSOR')")
    public ResponseEntity<Void> removerEvidencia(@PathVariable Long alunoId, @PathVariable Long evidenciaId,
                                                 Authentication auth) {
        evidenciaSalvaService.remover(alunoId, evidenciaId, usuarioLogado.funcionario(auth));
        return ResponseEntity.noContent().build();
    }
}
