package com.onePilates.agendamento.pacote.controller;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.pacote.dto.CreditoEspecialidadeDTO;
import com.onePilates.agendamento.pacote.service.CreditoAulaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CreditoAulaController.class)
@Import(TestSecurityConfig.class)
class CreditoAulaControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private CreditoAulaService creditoService;
    @MockBean
    private AlunoRepository alunoRepository;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    @Test
    @WithMockUser(authorities = "SECRETARIA")
    void secretariaVeTodasAsEspecialidades() throws Exception {
        when(creditoService.resumo(3L, false))
                .thenReturn(List.of(new CreditoEspecialidadeDTO(10L, "Pilates", 4, 6, 2)));

        mockMvc.perform(get("/api/alunos/3/creditos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].restantes").value(4))
                .andExpect(jsonPath("$[0].utilizados").value(6))
                .andExpect(jsonPath("$[0].agendados").value(2));
    }

    @Test
    @WithMockUser(authorities = "PROFESSOR")
    void professorNaoVeCreditos() throws Exception {
        mockMvc.perform(get("/api/alunos/3/creditos")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/aluno/creditos")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "ana@teste.com", authorities = "ALUNO")
    void alunoVeOsProprios() throws Exception {
        Aluno ana = new Aluno();
        ana.setId(3L);
        when(alunoRepository.findByEmail("ana@teste.com")).thenReturn(Optional.of(ana));
        when(creditoService.resumo(3L, true))
                .thenReturn(List.of(new CreditoEspecialidadeDTO(10L, "Pilates", 1, 0, 0)));

        mockMvc.perform(get("/api/aluno/creditos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].especialidade").value("Pilates"));
        mockMvc.perform(get("/api/alunos/3/creditos")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "sumiu@teste.com", authorities = "ALUNO")
    void alunoSemCadastroRecebeErro() throws Exception {
        when(alunoRepository.findByEmail("sumiu@teste.com")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/aluno/creditos")).andExpect(status().is4xxClientError());
    }
}
