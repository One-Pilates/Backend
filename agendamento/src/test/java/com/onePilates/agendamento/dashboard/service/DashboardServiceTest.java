package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.aluno.portal.service.PortalAlunoService;
import com.onePilates.agendamento.dashboard.repository.AuditoriaVisualizacaoRepository;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.AuditoriaVisualizacao;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.professor.service.ProfessorService;
import com.onePilates.agendamento.secretaria.service.SecretariaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DashboardServiceTest {

    private final SecretariaService secretariaService = mock(SecretariaService.class);
    private final ProfessorService professorService = mock(ProfessorService.class);
    private final PortalAlunoService portalAlunoService = mock(PortalAlunoService.class);
    private final AuditoriaVisualizacaoRepository auditoria = mock(AuditoriaVisualizacaoRepository.class);
    private final DashboardService service = new DashboardService(secretariaService, professorService, portalAlunoService, auditoria);

    private static Funcionario usuario(Long id, Role role) {
        Professor f = new Professor();
        f.setId(id);
        f.setRole(role);
        return f;
    }

    @Test
    void professorVeOProprioSemAuditoria() {
        service.professor(3L, 30, usuario(3L, Role.PROFESSOR));
        verify(professorService).respostaDashProfessora(3L, 30);
        verify(auditoria, never()).save(any());
    }

    @Test
    void professorNaoVeOutroProfessor() {
        assertThatThrownBy(() -> service.professor(4L, 30, usuario(3L, Role.PROFESSOR)))
                .isInstanceOf(AccessDeniedException.class);
        verify(professorService, never()).respostaDashProfessora(any(), any());
    }

    @Test
    void secretariaVeProfessorEFicaRegistrado() {
        service.professor(4L, 7, usuario(2L, Role.SECRETARIA));
        ArgumentCaptor<AuditoriaVisualizacao> c = ArgumentCaptor.forClass(AuditoriaVisualizacao.class);
        verify(auditoria).save(c.capture());
        assertThat(c.getValue().getPerfilAlvo()).isEqualTo("PROFESSOR");
        assertThat(c.getValue().getAlvoId()).isEqualTo(4L);
    }

    @Test
    void adminVeAlunoEFicaRegistrado() {
        service.aluno(10L, null, null, usuario(1L, Role.ADMINISTRADOR));
        verify(portalAlunoService).dashboardDoAluno(10L, null, null);
        verify(auditoria).save(any());
    }

    @Test
    void professorNaoVeGeralNemAluno() {
        assertThatThrownBy(() -> service.geral(30, usuario(3L, Role.PROFESSOR))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.aluno(10L, null, null, usuario(3L, Role.PROFESSOR))).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void periodoInvalido() {
        assertThatThrownBy(() -> service.geral(0, usuario(1L, Role.ADMINISTRADOR))).isInstanceOf(OperacaoInvalidaException.class);
        assertThatThrownBy(() -> service.geral(400, usuario(1L, Role.ADMINISTRADOR))).isInstanceOf(OperacaoInvalidaException.class);
    }
}
