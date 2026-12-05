package com.onePilates.agendamento.solicitacao;

import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento;
import com.onePilates.agendamento.solicitacao.dto.EspecialidadeSolicitavelDTO;
import com.onePilates.agendamento.solicitacao.dto.HorarioDisponivelDTO;
import com.onePilates.agendamento.solicitacao.dto.OpcoesConfirmacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.ProfessorOpcaoDTO;
import com.onePilates.agendamento.solicitacao.dto.ResultadoSolicitacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.SalaOpcaoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitacaoAgendamentoDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SolicitacaoAgendamentoController.class)
@Import(TestSecurityConfig.class)
class SolicitacaoAgendamentoControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private SolicitacaoAgendamentoService service;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    private final LocalDateTime seg9 = LocalDateTime.of(2026, 12, 7, 9, 0);
    private final SolicitacaoAgendamentoDTO dto = new SolicitacaoAgendamentoDTO(1L, 53L, "Ana", 1L, "Pilates", null, null,
            seg9, null, StatusSolicitacaoAgendamento.PENDENTE, null, seg9.minusDays(2), null, null, null);

    @Test
    @WithMockUser(username = "ana@teste.com", authorities = "ALUNO")
    void alunoVeEspecialidadesHorariosEPede() throws Exception {
        when(service.especialidades("ana@teste.com")).thenReturn(List.of(new EspecialidadeSolicitavelDTO(1L, "Pilates", 2,
                List.of(new ProfessorOpcaoDTO(5L, "Camila", null)))));
        when(service.horarios("ana@teste.com", 1L, LocalDate.of(2026, 12, 7), null, 5L)).thenReturn(List.of(
                new HorarioDisponivelDTO(seg9, HorarioDisponivelDTO.TURMA, 10L, 5L, "Camila", "Sala", 3, List.of())));
        when(service.solicitar(eq("ana@teste.com"), any())).thenReturn(
                new ResultadoSolicitacaoDTO(ResultadoSolicitacaoDTO.SOLICITADA, "ok", null, dto));
        when(service.minhas("ana@teste.com")).thenReturn(List.of(dto));
        when(service.cancelarMinha("ana@teste.com", 1L)).thenReturn(dto);

        mockMvc.perform(get("/api/aluno/solicitacoes/especialidades")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].professores[0].nome").value("Camila"));
        mockMvc.perform(get("/api/aluno/solicitacoes/horarios?especialidadeId=1&de=2026-12-07&professorId=5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].tipo").value("TURMA"));
        mockMvc.perform(post("/api/aluno/solicitacoes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"especialidadeId\":1,\"dataHora\":\"2026-12-07T09:00:00\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipo").value("SOLICITADA"));
        mockMvc.perform(get("/api/aluno/solicitacoes")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDENTE"));
        mockMvc.perform(delete("/api/aluno/solicitacoes/1")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "ana@teste.com", authorities = "ALUNO")
    void pedidoSemHorarioEInvalidoEAlunoNaoVeAFilaDaSecretaria() throws Exception {
        mockMvc.perform(post("/api/aluno/solicitacoes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"especialidadeId\":1}")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/solicitacoes-agendamento")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "SECRETARIA")
    void secretariaVeOpcoesConfirmaERecusa() throws Exception {
        when(service.pendentes()).thenReturn(List.of(dto));
        when(service.opcoes(1L)).thenReturn(new OpcoesConfirmacaoDTO(List.of(new ProfessorOpcaoDTO(5L, "Camila", null)),
                List.of(new SalaOpcaoDTO(3L, "Sala", 5))));
        when(service.confirmar(1L, 5L, 3L)).thenReturn(dto);
        when(service.confirmar(1L, null, null)).thenReturn(dto);
        when(service.recusar(1L, "cheio")).thenReturn(dto);
        when(service.recusar(eq(1L), isNull())).thenReturn(dto);

        mockMvc.perform(get("/api/solicitacoes-agendamento")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].aluno").value("Ana"));
        mockMvc.perform(get("/api/solicitacoes-agendamento/1/opcoes")).andExpect(status().isOk())
                .andExpect(jsonPath("$.salas[0].capacidade").value(5));
        mockMvc.perform(post("/api/solicitacoes-agendamento/1/confirmar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"professorId\":5,\"salaId\":3}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/solicitacoes-agendamento/1/confirmar")).andExpect(status().isOk());
        mockMvc.perform(post("/api/solicitacoes-agendamento/1/recusar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"cheio\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/solicitacoes-agendamento/1/recusar")).andExpect(status().isOk());

        verify(service).confirmar(1L, null, null);
        verify(service).recusar(1L, null);
        mockMvc.perform(get("/api/aluno/solicitacoes")).andExpect(status().isForbidden());
    }
}
