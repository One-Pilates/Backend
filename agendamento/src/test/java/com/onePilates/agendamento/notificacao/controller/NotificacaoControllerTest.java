package com.onePilates.agendamento.notificacao.controller;

import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.config.TestSecurityConfig;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.enums.TipoNotificacao;
import com.onePilates.agendamento.notificacao.dto.NotificacaoDTO;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificacaoController.class)
@Import(TestSecurityConfig.class)
class NotificacaoControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @MockBean
    private NotificacaoService service;
    @MockBean
    private JwtUtil jwtUtil;
    @MockBean
    private FuncionarioRepository funcionarioRepository;

    @Test
    void semLoginNaoAcessa() throws Exception {
        mockMvc.perform(get("/api/notificacoes")).andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(username = "ana@t.com", authorities = "ALUNO")
    void listaEContaAsNaoLidas() throws Exception {
        when(service.listar(any())).thenReturn(List.of(new NotificacaoDTO(7L, TipoNotificacao.CONFIRMAR_PRESENCA,
                "Confirme sua presença", "M", 10L, false, LocalDateTime.of(2026, 12, 5, 12, 0))));
        when(service.contarNaoLidas(any())).thenReturn(3L);

        mockMvc.perform(get("/api/notificacoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("CONFIRMAR_PRESENCA"))
                .andExpect(jsonPath("$[0].agendamentoId").value(10));
        mockMvc.perform(get("/api/notificacoes/nao-lidas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.naoLidas").value(3));
    }

    @Test
    @WithMockUser(username = "sec@t.com", authorities = "SECRETARIA")
    void marcaComoLidas() throws Exception {
        when(service.marcarTodasComoLidas(any())).thenReturn(2);

        mockMvc.perform(patch("/api/notificacoes/7/lida")).andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/notificacoes/lidas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marcadas").value(2));
        verify(service).marcarComoLida(any(), eq(7L));
    }

    @Test
    @WithMockUser(username = "prof@t.com", authorities = "PROFESSOR")
    void registraERemoveOCelular() throws Exception {
        mockMvc.perform(post("/api/notificacoes/dispositivos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"ExponentPushToken[abc]\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/notificacoes/dispositivos").param("token", "ExponentPushToken[abc]"))
                .andExpect(status().isNoContent());
        verify(service).registrarDispositivo(any(), eq("ExponentPushToken[abc]"));
        verify(service).removerDispositivo(any(), eq("ExponentPushToken[abc]"));
    }
}
