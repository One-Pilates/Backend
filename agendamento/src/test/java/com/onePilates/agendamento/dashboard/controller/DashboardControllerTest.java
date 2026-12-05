package com.onePilates.agendamento.dashboard.controller;

import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
import com.onePilates.agendamento.dashboard.service.DashboardEtlService;
import com.onePilates.agendamento.dashboard.service.DashboardService;
import com.onePilates.agendamento.dashboard.service.TendenciasService;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({TestSecurityConfig.class, UsuarioLogado.class})
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private DashboardService dashboardService;
    @MockBean
    private DashboardEtlService dashboardEtlService;
    @MockBean
    private TendenciasService tendenciasService;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    private void logado(String email, Long id, Role role) {
        Professor p = new Professor();
        p.setId(id);
        p.setRole(role);
        when(funcionarioRepository.findByEmail(email)).thenReturn(Optional.of(p));
    }

    @Test
    @WithMockUser(username = "sec@one.com", authorities = "SECRETARIA")
    void secretariaVeGeral() throws Exception {
        logado("sec@one.com", 2L, Role.SECRETARIA);
        mockMvc.perform(get("/api/dashboard/geral?dias=7")).andExpect(status().isOk());
        verify(dashboardService).geral(eq(7), any());
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void professorNaoVeGeralNemAluno() throws Exception {
        mockMvc.perform(get("/api/dashboard/geral")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dashboard/aluno/10")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "aluno@one.com", authorities = "ALUNO")
    void alunoNaoVeDashboardDeProfessor() throws Exception {
        mockMvc.perform(get("/api/dashboard/professor/3")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "adm@one.com", authorities = "ADMINISTRADOR")
    void adminVeAlunoComPeriodo() throws Exception {
        logado("adm@one.com", 1L, Role.ADMINISTRADOR);
        mockMvc.perform(get("/api/dashboard/aluno/10?de=2026-11-01&ate=2026-11-30")).andExpect(status().isOk());
        verify(dashboardService).aluno(eq(10L), eq(java.time.LocalDate.of(2026, 11, 1)), eq(java.time.LocalDate.of(2026, 11, 30)), any());
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void professorVeBaseDeEvidencias() throws Exception {
        when(dashboardEtlService.dashboard()).thenReturn(new DashboardEtlDTO(
                new DashboardEtlDTO.Kpis(10, 20, 95.0, 80.0, null, "snap.zip", 1L),
                java.util.List.of(new DashboardEtlDTO.Grupo("forca", "Força", 7)), java.util.List.of()));
        mockMvc.perform(get("/api/dashboard/etl"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.kpis.estudos").value(10))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.grupos[0].rotulo").value("Força"));
    }

    @Test
    @WithMockUser(username = "aluno@one.com", authorities = "ALUNO")
    void alunoNaoVeBaseDeEvidencias() throws Exception {
        mockMvc.perform(get("/api/dashboard/etl")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "adm@one.com", authorities = "ADMINISTRADOR")
    void adminVeTendenciasFiltradasPorProfessor() throws Exception {
        logado("adm@one.com", 1L, Role.ADMINISTRADOR);
        mockMvc.perform(get("/api/dashboard/tendencias?dias=90&professorId=5")).andExpect(status().isOk());
        verify(tendenciasService).tendencias(eq(90), eq(5L), any());
    }

    @Test
    @WithMockUser(username = "aluno@one.com", authorities = "ALUNO")
    void alunoNaoVeTendencias() throws Exception {
        mockMvc.perform(get("/api/dashboard/tendencias")).andExpect(status().isForbidden());
    }
}
