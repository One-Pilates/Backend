package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.ausencia.conflito.dto.ConflitoAusenciaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.HistoricoAulaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.SubstitutoDTO;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ConflitoAusenciaController.class)
@Import(TestSecurityConfig.class)
class ConflitoAusenciaControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private ConflitoAusenciaService service;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    private final ConflitoAusenciaDTO dto = new ConflitoAusenciaDTO(10L, 1L, 5L, "Camila",
            LocalDateTime.of(2026, 12, 10, 9, 0), "Pilates na Sala 1", LocalDateTime.of(2026, 12, 8, 9, 0),
            StatusConflitoAusencia.PENDENTE, null, null);

    @Test
    @WithMockUser(authorities = "SECRETARIA")
    void secretariaVePendentesESubstitutosETroca() throws Exception {
        when(service.pendentes()).thenReturn(List.of(dto));
        when(service.substitutos(10L)).thenReturn(List.of(new SubstitutoDTO(6L, "Bruno")));
        when(service.substituir(10L, 6L)).thenReturn(dto);

        mockMvc.perform(get("/api/conflitos-ausencia")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].professorAusente").value("Camila"));
        mockMvc.perform(get("/api/conflitos-ausencia/10/substitutos")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Bruno"));
        mockMvc.perform(post("/api/conflitos-ausencia/10/substituir").contentType(MediaType.APPLICATION_JSON)
                .content("{\"professorId\":6}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/conflitos-ausencia/10/substituir").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        verify(service).substituir(10L, 6L);
    }

    @Test
    @WithMockUser(authorities = "ADMINISTRADOR")
    void adminCancelaComOuSemMotivo() throws Exception {
        mockMvc.perform(post("/api/conflitos-ausencia/10/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"sem substituto\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mensagem").value("Aula cancelada"));
        mockMvc.perform(post("/api/conflitos-ausencia/11/cancelar")).andExpect(status().isOk());
        verify(service).cancelar(10L, "sem substituto");
        verify(service).cancelar(org.mockito.ArgumentMatchers.eq(11L), isNull());
    }

    @Test
    @WithMockUser(authorities = "PROFESSOR")
    void professorSoVeOHistorico() throws Exception {
        when(service.historico(1L)).thenReturn(List.of(new HistoricoAulaDTO(1L, AcaoHistoricoAula.PROFESSOR_TROCADO,
                "Sec", "Troca", LocalDateTime.of(2026, 12, 5, 12, 0))));

        mockMvc.perform(get("/api/agendamentos/1/historico")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].autor").value("Sec"));
        mockMvc.perform(get("/api/conflitos-ausencia")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/conflitos-ausencia/10/cancelar")).andExpect(status().isForbidden());
    }
}
