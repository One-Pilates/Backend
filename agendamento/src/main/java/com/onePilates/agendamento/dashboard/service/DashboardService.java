package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.aluno.portal.dto.DashboardAlunoDTO;
import com.onePilates.agendamento.aluno.portal.service.PortalAlunoService;
import com.onePilates.agendamento.dashboard.dto.ResponsDashSecretariaAdmDTO;
import com.onePilates.agendamento.dashboard.dto.RespostaDashProfessoraDTO;
import com.onePilates.agendamento.dashboard.repository.AuditoriaVisualizacaoRepository;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.AuditoriaVisualizacao;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.professor.service.ProfessorService;
import com.onePilates.agendamento.secretaria.service.SecretariaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Dashboards por perfil (NF-03). O professor vê só o próprio; admin e secretaria veem a visão geral
 * e qualquer professor ou aluno pelo filtro de usuário. Ninguém edita layout, e cada visualização
 * do dashboard de outra pessoa fica registrada.
 */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final SecretariaService secretariaService;
    private final ProfessorService professorService;
    private final PortalAlunoService portalAlunoService;
    private final AuditoriaVisualizacaoRepository auditoriaRepository;

    public DashboardService(SecretariaService secretariaService, ProfessorService professorService,
                            PortalAlunoService portalAlunoService, AuditoriaVisualizacaoRepository auditoriaRepository) {
        this.secretariaService = secretariaService;
        this.professorService = professorService;
        this.portalAlunoService = portalAlunoService;
        this.auditoriaRepository = auditoriaRepository;
    }

    public ResponsDashSecretariaAdmDTO geral(int dias, Funcionario usuario) {
        exigirGestao(usuario);
        return secretariaService.respostaDashSecretariaAdm(validarDias(dias));
    }

    public RespostaDashProfessoraDTO professor(Long professorId, int dias, Funcionario usuario) {
        boolean proprio = usuario.getRole() == Role.PROFESSOR && usuario.getId().equals(professorId);
        if (!proprio) {
            exigirGestao(usuario);
        }
        RespostaDashProfessoraDTO resposta = professorService.respostaDashProfessora(professorId, validarDias(dias));
        if (!proprio) {
            auditar(usuario, "PROFESSOR", professorId);
        }
        return resposta;
    }

    public DashboardAlunoDTO aluno(Long alunoId, LocalDate de, LocalDate ate, Funcionario usuario) {
        exigirGestao(usuario);
        DashboardAlunoDTO resposta = portalAlunoService.dashboardDoAluno(alunoId, de, ate);
        auditar(usuario, "ALUNO", alunoId);
        return resposta;
    }

    static int validarDias(int dias) {
        if (dias < 1 || dias > 365) {
            throw new OperacaoInvalidaException("Período deve estar entre 1 e 365 dias");
        }
        return dias;
    }

    private static void exigirGestao(Funcionario usuario) {
        if (usuario.getRole() != Role.ADMINISTRADOR && usuario.getRole() != Role.SECRETARIA) {
            throw new AccessDeniedException("Só administração e secretaria veem o dashboard de outros usuários");
        }
    }

    private void auditar(Funcionario usuario, String perfilAlvo, Long alvoId) {
        try {
            AuditoriaVisualizacao a = new AuditoriaVisualizacao();
            a.setVisualizador(usuario);
            a.setPerfilAlvo(perfilAlvo);
            a.setAlvoId(alvoId);
            a.setVisualizadoEm(LocalDateTime.now());
            auditoriaRepository.save(a);
        } catch (RuntimeException ex) {
            log.error("[DASHBOARD] Falha ao registrar a visualização de {} {}", perfilAlvo, alvoId, ex);
        }
    }
}
