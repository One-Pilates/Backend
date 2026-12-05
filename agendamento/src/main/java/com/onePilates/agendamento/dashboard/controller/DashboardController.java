package com.onePilates.agendamento.dashboard.controller;

import com.onePilates.agendamento.aluno.portal.dto.DashboardAlunoDTO;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.dashboard.dto.ResponsDashSecretariaAdmDTO;
import com.onePilates.agendamento.dashboard.dto.RespostaDashProfessoraDTO;
import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
import com.onePilates.agendamento.dashboard.service.DashboardEtlService;
import com.onePilates.agendamento.dashboard.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final UsuarioLogado usuarioLogado;
    private final DashboardEtlService dashboardEtlService;

    public DashboardController(DashboardService dashboardService, UsuarioLogado usuarioLogado,
                               DashboardEtlService dashboardEtlService) {
        this.dashboardService = dashboardService;
        this.usuarioLogado = usuarioLogado;
        this.dashboardEtlService = dashboardEtlService;
    }

    @GetMapping("/etl")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    @Operation(summary = "Indicadores da base de evidências (ETL): estudos, resumos, randomizados e última carga")
    public ResponseEntity<DashboardEtlDTO> etl() {
        return ResponseEntity.ok(dashboardEtlService.dashboard());
    }

    @GetMapping("/geral")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Visão geral do estúdio (admin e secretaria)")
    public ResponseEntity<ResponsDashSecretariaAdmDTO> geral(@RequestParam(defaultValue = "30") int dias,
                                                             Authentication auth) {
        return ResponseEntity.ok(dashboardService.geral(dias, usuarioLogado.funcionario(auth)));
    }

    @GetMapping("/professor/{professorId}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    @Operation(summary = "Dashboard de um professor: o próprio professor, admin ou secretaria")
    public ResponseEntity<RespostaDashProfessoraDTO> professor(@PathVariable Long professorId,
                                                               @RequestParam(defaultValue = "30") int dias,
                                                               Authentication auth) {
        return ResponseEntity.ok(dashboardService.professor(professorId, dias, usuarioLogado.funcionario(auth)));
    }

    @GetMapping("/aluno/{alunoId}")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Dashboard de um aluno, para admin e secretaria (o aluno usa /api/aluno/dashboard)")
    public ResponseEntity<DashboardAlunoDTO> aluno(
            @PathVariable Long alunoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            Authentication auth) {
        return ResponseEntity.ok(dashboardService.aluno(alunoId, de, ate, usuarioLogado.funcionario(auth)));
    }
}
