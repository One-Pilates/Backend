package com.onePilates.agendamento.evidencia.controller;

import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.dto.StatusPesquisaEvidencia;
import com.onePilates.agendamento.evidencia.service.EvidenciaService;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EvidenciaController.class)
@Import({TestSecurityConfig.class, UsuarioLogado.class})
class EvidenciaControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private EvidenciaService evidenciaService;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void professorPesquisa() throws Exception {
        Professor p = new Professor();
        p.setId(3L);
        p.setRole(Role.PROFESSOR);
        when(funcionarioRepository.findByEmail("prof@one.com")).thenReturn(Optional.of(p));
        when(evidenciaService.pesquisar(any(), any())).thenReturn(new PesquisaEvidenciaResponseDTO(
                StatusPesquisaEvidencia.OK, "ok", "low back pain", 40, List.of(), EvidenciaService.AVISO, null, List.of(), List.of()));

        mockMvc.perform(post("/api/ia/evidencias").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tema\":\"dor lombar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.termosUsados").value("low back pain"));
    }

    @Test
    @WithMockUser(username = "sec@one.com", authorities = "SECRETARIA")
    void secretariaRecebe403() throws Exception {
        mockMvc.perform(post("/api/ia/evidencias").contentType(MediaType.APPLICATION_JSON).content("{\"tema\":\"dor\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void limiteAcimaDeDezEhInvalido() throws Exception {
        mockMvc.perform(post("/api/ia/evidencias").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tema\":\"dor\",\"limite\":50}"))
                .andExpect(status().isBadRequest());
    }
}
