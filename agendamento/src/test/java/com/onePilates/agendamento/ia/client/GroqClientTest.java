package com.onePilates.agendamento.ia.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class GroqClientTest {

    private GroqClient client;
    private HttpClient http;

    @BeforeEach
    void setUp() {
        client = new GroqClient();
        http = mock(HttpClient.class);
        ReflectionTestUtils.setField(client, "httpClient", http);
        ReflectionTestUtils.setField(client, "groqApiKey", " chave-falsa ");
        ReflectionTestUtils.setField(client, "model", "modelo-teste");
        ReflectionTestUtils.setField(client, "whisperModel", "whisper-teste");
    }

    private static HttpResponse<String> resposta(int status, String corpo) {
        HttpResponse<String> r = mock(HttpResponse.class);
        when(r.statusCode()).thenReturn(status);
        when(r.body()).thenReturn(corpo);
        return r;
    }

    private void responder(HttpResponse<String>... respostas) throws Exception {
        var stub = doReturn(respostas[0]);
        for (int i = 1; i < respostas.length; i++) {
            stub = stub.doReturn(respostas[i]);
        }
        stub.when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    private static final String OK = """
            {"choices":[{"message":{"role":"assistant","content":"olá"},"finish_reason":"stop"}],
             "usage":{"prompt_tokens":10,"completion_tokens":2,"total_tokens":12}}""";

    /** Lê o corpo enviado num HttpRequest (o BodyPublisher é reativo). */
    private static String corpo(HttpRequest request) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override public void onSubscribe(Flow.Subscription s) { s.request(Long.MAX_VALUE); }
            @Override public void onNext(ByteBuffer item) {
                byte[] b = new byte[item.remaining()];
                item.get(b);
                out.writeBytes(b);
            }
            @Override public void onError(Throwable t) { }
            @Override public void onComplete() { }
        });
        return out.toString(StandardCharsets.UTF_8);
    }

    @Test
    void chatDevolveOTextoEEnviaOModeloCorreto() throws Exception {
        responder(resposta(200, OK));

        String texto = client.chat(List.of(Map.of("role", "user", "content", "oi")), 0.2, 50);

        assertThat(texto).isEqualTo("olá");
        ArgumentCaptor<HttpRequest> req = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(req.getValue().headers().firstValue("Authorization")).contains("Bearer chave-falsa");
        Map<String, Object> body = new ObjectMapper().readValue(corpo(req.getValue()), Map.class);
        assertThat(body).containsEntry("model", "modelo-teste").containsEntry("max_tokens", 50)
                .doesNotContainKey("tools");
    }

    @Test
    void chatComToolsEnviaAsFerramentasEAvisaRespostaCortada() throws Exception {
        responder(resposta(200, """
                {"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"c1"}]},"finish_reason":"length"}]}"""));

        Map<String, Object> msg = client.chatComTools(List.of(Map.of("role", "user", "content", "oi")),
                List.of(Map.of("type", "function")), 0.1, 100);

        assertThat(msg).containsKey("tool_calls");
        ArgumentCaptor<HttpRequest> req = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(corpo(req.getValue())).contains("\"tool_choice\":\"auto\"");
    }

    @Test
    void chatSemConteudoFalha() throws Exception {
        responder(resposta(200, "{\"choices\":[{\"message\":{\"role\":\"assistant\"}}]}"));
        assertThatThrownBy(() -> client.chat(List.of(), 0.1, 10)).hasMessageContaining("não contém o conteúdo");
    }

    @Test
    void respostasInvalidasViramErro() throws Exception {
        responder(resposta(500, "erro interno"));
        assertThatThrownBy(() -> client.chatComTools(List.of(), null, 0.1, 10)).hasMessageContaining("erro 500");

        responder(resposta(200, "{\"choices\":[]}"));
        assertThatThrownBy(() -> client.chatComTools(List.of(), List.of(), 0.1, 10)).hasMessageContaining("choices");

        responder(resposta(200, "{\"choices\":[{\"finish_reason\":\"stop\"}]}"));
        assertThatThrownBy(() -> client.chatComTools(List.of(), null, 0.1, 10)).hasMessageContaining("mensagem");
    }

    @Test
    void esperaENovaTentativaQuandoRecebe429() throws Exception {
        responder(resposta(429, "Please try again in 1ms"), resposta(200, OK));

        assertThat(client.chat(List.of(), 0.1, 10)).isEqualTo("olá");
        verify(http, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void desisteDo429QuandoAEsperaPassaDoOrcamento() throws Exception {
        responder(resposta(429, "Please try again in 50s"));

        assertThatThrownBy(() -> client.chat(List.of(), 0.1, 10)).hasMessageContaining("erro 429");
        verify(http, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void transcreveAudioEMontaOMultipart() throws Exception {
        responder(resposta(200, "{\"text\":\"  marque uma aula  \"}"));

        String texto = client.transcreverAudio(new byte[]{1, 2, 3}, "gravacao.webm", "audio/webm");

        assertThat(texto).isEqualTo("marque uma aula");
        ArgumentCaptor<HttpRequest> req = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
        String enviado = corpo(req.getValue());
        assertThat(enviado).contains("filename=\"gravacao.webm\"").contains("whisper-teste")
                .contains("name=\"language\"").contains("Content-Type: audio/webm");
        assertThat(req.getValue().headers().firstValue("Content-Type").orElseThrow()).startsWith("multipart/form-data");
    }

    @Test
    void transcricaoAjustaONomeDoArquivoPeloTipo() throws Exception {
        Map<String, String> esperado = Map.of(
                "audio/wav", "voz.wav", "audio/ogg", "voz.ogg", "audio/mpeg", "voz.mp3",
                "audio/flac", "voz.flac", "video/mp4", "voz.mp4", "audio/webm", "voz.webm", "", "voz.m4a");
        for (Map.Entry<String, String> caso : esperado.entrySet()) {
            reset(http);
            responder(resposta(200, "{\"text\":\"ok\"}"));
            client.transcreverAudio(new byte[]{1}, "voz.xyz", caso.getKey());
            ArgumentCaptor<HttpRequest> req = ArgumentCaptor.forClass(HttpRequest.class);
            verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
            assertThat(corpo(req.getValue())).as(caso.getKey()).contains("filename=\"" + caso.getValue() + "\"");
        }

        reset(http);
        responder(resposta(200, "{}"));
        assertThat(client.transcreverAudio(new byte[]{1}, null, null)).isEmpty();
        ArgumentCaptor<HttpRequest> req = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(corpo(req.getValue())).contains("filename=\"audio.m4a\"").contains("Content-Type: audio/m4a");

        reset(http);
        responder(resposta(200, "{\"text\":\"ok\"}"));
        client.transcreverAudio(new byte[]{1}, "semextensao", "audio/ogg");
        verify(http).send(req.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(corpo(req.getValue())).contains("filename=\"audio.ogg\"");
    }

    @Test
    void transcricaoTrataErros() throws Exception {
        assertThatThrownBy(() -> client.transcreverAudio(new byte[0], "a.mp3", "audio/mpeg"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.transcreverAudio(null, "a.mp3", "audio/mpeg"))
                .isInstanceOf(IllegalArgumentException.class);

        responder(resposta(429, "try again in 1ms"), resposta(400, "arquivo inválido"));
        assertThatThrownBy(() -> client.transcreverAudio(new byte[]{1}, "a.mp3", "audio/mpeg"))
                .hasMessageContaining("status 400");

        reset(http);
        responder(resposta(429, "try again in 60s"));
        assertThatThrownBy(() -> client.transcreverAudio(new byte[]{1}, "a.mp3", "audio/mpeg"))
                .hasMessageContaining("status 429");
    }

    @Test
    void interrupcaoNaChamadaRestauraOFlagDaThread() throws Exception {
        doThrow(new InterruptedException("parou")).when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        try {
            assertThatThrownBy(() -> client.chatComTools(List.of(), null, 0.1, 10)).hasMessageContaining("interrompida");
            assertThat(Thread.interrupted()).isTrue(); // lê e limpa o flag
            assertThatThrownBy(() -> client.transcreverAudio(new byte[]{1, 2}, "a.m4a", "audio/m4a"))
                    .hasMessageContaining("interrompida");
            assertThat(Thread.interrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
