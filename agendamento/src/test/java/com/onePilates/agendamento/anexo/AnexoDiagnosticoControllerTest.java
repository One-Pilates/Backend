package com.onePilates.agendamento.anexo;

import com.onePilates.agendamento.anexo.dto.AnexoDiagnosticoDTO;
import com.onePilates.agendamento.anexo.dto.ArquivoAnexo;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AnexoDiagnosticoController.class)
@Import({TestSecurityConfig.class, UsuarioLogado.class})
class AnexoDiagnosticoControllerTest {

    private static final String BASE = "/api/alunos/1/diagnosticos/7/anexos";

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private AnexoDiagnosticoService service;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    private Professor prof;

    @BeforeEach
    void setUp() {
        prof = new Professor();
        prof.setId(3L);
        prof.setRole(Role.PROFESSOR);
        when(funcionarioRepository.findByEmail("prof@one.com")).thenReturn(Optional.of(prof));
    }

    private AnexoDiagnosticoDTO dto() {
        return new AnexoDiagnosticoDTO(2L, 7L, "laudo.pdf", "application/pdf", 10L, LocalDateTime.of(2026, 12, 5, 10, 0), "Camila");
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void lista() throws Exception {
        when(service.listar(1L, 7L, prof)).thenReturn(List.of(dto()));
        mockMvc.perform(get(BASE)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("laudo.pdf"))
                .andExpect(jsonPath("$[0].arquivo").doesNotExist());
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void envia() throws Exception {
        MockMultipartFile f = new MockMultipartFile("arquivo", "laudo.pdf", "application/pdf", "%PDF".getBytes());
        when(service.enviar(eq(1L), eq(7L), any(), eq(prof))).thenReturn(dto());
        mockMvc.perform(multipart(BASE).file(f)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2));
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void baixaSemCacheENaoDeixaONavegadorAdivinharOTipo() throws Exception {
        when(service.baixar(1L, 7L, 2L, prof)).thenReturn(new ArquivoAnexo("raio x.jpg", "image/jpeg", new byte[]{1, 2}));
        mockMvc.perform(get(BASE + "/2/arquivo")).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(new byte[]{1, 2}))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")));
    }

    @Test
    @WithMockUser(username = "prof@one.com", authorities = "PROFESSOR")
    void exclui() throws Exception {
        mockMvc.perform(delete(BASE + "/2")).andExpect(status().isNoContent());
        verify(service).excluir(1L, 7L, 2L, prof);
    }

    @Test
    @WithMockUser(username = "aluno@one.com", authorities = "ALUNO")
    void alunoNaoAcessa() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isForbidden());
    }
}
