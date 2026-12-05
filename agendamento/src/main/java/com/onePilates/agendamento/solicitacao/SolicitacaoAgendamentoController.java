package com.onePilates.agendamento.solicitacao;

import com.onePilates.agendamento.solicitacao.dto.ConfirmarSolicitacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.EspecialidadeSolicitavelDTO;
import com.onePilates.agendamento.solicitacao.dto.HorarioDisponivelDTO;
import com.onePilates.agendamento.solicitacao.dto.OpcoesConfirmacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.RecusarSolicitacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.ResultadoSolicitacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitacaoAgendamentoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitarAgendamentoDTO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class SolicitacaoAgendamentoController {

    private final SolicitacaoAgendamentoService service;

    public SolicitacaoAgendamentoController(SolicitacaoAgendamentoService service) {
        this.service = service;
    }

    // ------------------------------------------------------------------ aluno (identificado pelo token)

    @GetMapping("/aluno/solicitacoes/especialidades")
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "Especialidades em que o aluno tem crédito livre, com os professores de cada uma")
    public ResponseEntity<List<EspecialidadeSolicitavelDTO>> especialidades(Authentication auth) {
        return ResponseEntity.ok(service.especialidades(auth.getName()));
    }

    @GetMapping("/aluno/solicitacoes/horarios")
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "Turmas com vaga (entrada direta) e horários livres (pedido) na especialidade")
    public ResponseEntity<List<HorarioDisponivelDTO>> horarios(
            @RequestParam Long especialidadeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long professorId,
            Authentication auth) {
        return ResponseEntity.ok(service.horarios(auth.getName(), especialidadeId, de, ate, professorId));
    }

    @PostMapping("/aluno/solicitacoes")
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "Entra na turma com vaga ou envia o pedido para a secretaria")
    public ResponseEntity<ResultadoSolicitacaoDTO> solicitar(@Valid @RequestBody SolicitarAgendamentoDTO dto,
                                                             Authentication auth) {
        return ResponseEntity.ok(service.solicitar(auth.getName(), dto));
    }

    @GetMapping("/aluno/solicitacoes")
    @PreAuthorize("hasAuthority('ALUNO')")
    public ResponseEntity<List<SolicitacaoAgendamentoDTO>> minhas(Authentication auth) {
        return ResponseEntity.ok(service.minhas(auth.getName()));
    }

    @DeleteMapping("/aluno/solicitacoes/{id}")
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "Desiste de um pedido ainda sem resposta")
    public ResponseEntity<SolicitacaoAgendamentoDTO> cancelarMinha(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(service.cancelarMinha(auth.getName(), id));
    }

    // ------------------------------------------------------------------ secretaria e administração

    @GetMapping("/solicitacoes-agendamento")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Pedidos de aula esperando resposta, do horário mais próximo ao mais distante")
    public ResponseEntity<List<SolicitacaoAgendamentoDTO>> pendentes() {
        return ResponseEntity.ok(service.pendentes());
    }

    @GetMapping("/solicitacoes-agendamento/{id}/opcoes")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Professores e salas livres no horário do pedido")
    public ResponseEntity<OpcoesConfirmacaoDTO> opcoes(@PathVariable Long id) {
        return ResponseEntity.ok(service.opcoes(id));
    }

    @PostMapping("/solicitacoes-agendamento/{id}/confirmar")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Cria a aula e avisa o aluno")
    public ResponseEntity<SolicitacaoAgendamentoDTO> confirmar(@PathVariable Long id,
                                                               @RequestBody(required = false) ConfirmarSolicitacaoDTO dto) {
        return ResponseEntity.ok(service.confirmar(id, dto == null ? null : dto.professorId(),
                dto == null ? null : dto.salaId()));
    }

    @PostMapping("/solicitacoes-agendamento/{id}/recusar")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Recusa o pedido; o crédito reservado fica livre e o aluno é avisado")
    public ResponseEntity<SolicitacaoAgendamentoDTO> recusar(@PathVariable Long id,
                                                             @Valid @RequestBody(required = false) RecusarSolicitacaoDTO dto) {
        return ResponseEntity.ok(service.recusar(id, dto == null ? null : dto.motivo()));
    }
}
