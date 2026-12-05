package com.onePilates.agendamento.aluno.controller;

import com.onePilates.agendamento.aluno.service.FotoAlunoService;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FotoAlunoController.class)
@Import(TestSecurityConfig.class)
class FotoAlunoControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private FotoAlunoService service;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    private final MockMultipartFile foto = new MockMultipartFile("arquivo", "f.jpg", "image/jpeg", new byte[]{1});

    @Test
    @WithMockUser(username = "ana@teste.com", authorities = "ALUNO")
    void alunoTrocaEApagaAPropria() throws Exception {
        when(service.atualizarPorEmail(eq("ana@teste.com"), any())).thenReturn("alunos/1/f.jpg");
        mockMvc.perform(multipart("/api/aluno/foto").file(foto)).andExpect(status().isOk())
                .andExpect(jsonPath("$.foto").value("alunos/1/f.jpg"));
        mockMvc.perform(delete("/api/aluno/foto")).andExpect(status().isNoContent());
        verify(service).removerPorEmail("ana@teste.com");
    }

    @Test
    @WithMockUser(username = "sec@one.com", authorities = "SECRETARIA")
    void secretariaTrocaEApagaDoAluno() throws Exception {
        when(service.atualizar(eq(4L), any())).thenReturn("alunos/4/f.jpg");
        mockMvc.perform(multipart("/api/alunos/4/foto").file(foto)).andExpect(status().isOk())
                .andExpect(jsonPath("$.foto").value("alunos/4/f.jpg"));
        mockMvc.perform(delete("/api/alunos/4/foto")).andExpect(status().isNoContent());
        verify(service).remover(4L);
    }

    @Test
    @WithMockUser(username = "ana@teste.com", authorities = "ALUNO")
    void alunoNaoTrocaFotoDeOutro() throws Exception {
        mockMvc.perform(multipart("/api/alunos/4/foto").file(foto)).andExpect(status().isForbidden());
    }
}
