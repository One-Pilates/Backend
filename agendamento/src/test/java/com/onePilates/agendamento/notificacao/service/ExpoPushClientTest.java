package com.onePilates.agendamento.notificacao.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExpoPushClientTest {

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> resposta(int status) {
        HttpResponse<String> r = mock(HttpResponse.class);
        when(r.statusCode()).thenReturn(status);
        when(r.body()).thenReturn("{}");
        return r;
    }

    @Test
    void montaUmaMensagemPorToken() {
        List<Map<String, Object>> m = ExpoPushClient.mensagens(List.of("a", "b"), "T", "C", Map.of("k", 1));
        assertEquals(2, m.size());
        assertEquals("b", m.get(1).get("to"));
        assertEquals("T", m.get(0).get("title"));
        assertEquals("C", m.get(0).get("body"));
        assertEquals("default", m.get(0).get("channelId"));
        assertEquals(Map.of("k", 1), m.get(0).get("data"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void enviaParaOExpoSemBloquear() {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> ok = resposta(200);
        HttpResponse<String> erro = resposta(500);
        when(http.sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(CompletableFuture.completedFuture(ok))
                .thenReturn(CompletableFuture.completedFuture(erro))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("sem rede")));
        ExpoPushClient c = new ExpoPushClient(http, new ObjectMapper(), "https://exp.host/--/api/v2/push/send", true);

        assertTrue(c.enviar(List.of("ExponentPushToken[a]"), "T", "C", Map.of()));
        assertTrue(c.enviar(List.of("ExponentPushToken[a]"), "T", "C", Map.of()));
        assertTrue(c.enviar(List.of("ExponentPushToken[a]"), "T", "C", Map.of()));
        verify(http, times(3)).sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void naoEnviaDesligadoSemTokenOuComErro() {
        HttpClient http = mock(HttpClient.class);
        assertFalse(new ExpoPushClient(http, new ObjectMapper(), "https://x", false).enviar(List.of("t"), "T", "C", Map.of()));
        ExpoPushClient ligado = new ExpoPushClient(http, new ObjectMapper(), "https://x", true);
        assertFalse(ligado.enviar(List.of(), "T", "C", Map.of()));
        assertFalse(ligado.enviar(null, "T", "C", Map.of()));
        when(http.sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new IllegalStateException("x"));
        assertFalse(ligado.enviar(List.of("t"), "T", "C", Map.of()));
        verify(http, times(1)).sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void construtorDoSpring() {
        assertNotNull(new ExpoPushClient(new ObjectMapper(), "https://x", false));
    }
}
