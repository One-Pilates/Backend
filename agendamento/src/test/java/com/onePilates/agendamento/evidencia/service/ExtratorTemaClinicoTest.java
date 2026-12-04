package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.evidencia.dto.TemaClinicoDTO;
import com.onePilates.agendamento.ia.client.GroqClient;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExtratorTemaClinicoTest {

    private final GroqClient groq = mock(GroqClient.class);
    private final ExtratorTemaClinico extrator = new ExtratorTemaClinico(groq);

    @Test
    void normalizarTemaLimpaCaracteresEPalavras() {
        assertThat(ExtratorTemaClinico.normalizarTema("Low-Back Pain!")).isEqualTo("low-back pain");
        assertThat(ExtratorTemaClinico.normalizarTema("a b c d e f g h")).isEqualTo("a b c d e f");
        assertThat(ExtratorTemaClinico.normalizarTema("123")).isNull();
        assertThat(ExtratorTemaClinico.normalizarTema("'; DROP TABLE x; --")).isNull();
    }

    @Test
    void dicionarioTraduzSemAcento() {
        assertThat(ExtratorTemaClinico.traduzirPorDicionario("Hérnia de disco na lombar")).isEqualTo("disc herniation");
        assertThat(ExtratorTemaClinico.traduzirPorDicionario("aluna quer melhorar o humor")).isNull();
    }

    @Test
    void detectaSinalDeUrgencia() {
        assertThat(ExtratorTemaClinico.temSinalDeUrgencia("Dormência súbita na perna")).isTrue();
        assertThat(ExtratorTemaClinico.temSinalDeUrgencia("dor lombar crônica")).isFalse();
    }

    @Test
    void extrairObjetoJsonIgnoraTextoEmVolta() {
        assertThat(ExtratorTemaClinico.extrairObjetoJson("ok: {\"a\":1} fim")).isEqualTo("{\"a\":1}");
        assertThatThrownBy(() -> ExtratorTemaClinico.extrairObjetoJson("sem json")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usaRespostaDoModelo() {
        when(groq.chat(anyList(), anyDouble(), anyInt()))
                .thenReturn("{\"tema\":\"low back pain\",\"idade\":45,\"urgencia\":false,\"semTermoClinico\":false}");
        TemaClinicoDTO tema = extrator.extrair("dor lombar crônica");
        assertThat(tema.tema()).isEqualTo("low back pain");
        assertThat(tema.idade()).isEqualTo(45);
        assertThat(tema.urgencia()).isFalse();
    }

    @Test
    void caiNoDicionarioQuandoModeloFalha() {
        when(groq.chat(anyList(), anyDouble(), anyInt())).thenThrow(new RuntimeException("timeout"));
        TemaClinicoDTO tema = extrator.extrair("artrose no joelho após queda recente");
        assertThat(tema.tema()).isEqualTo("osteoarthritis knee pain");
        assertThat(tema.urgencia()).isTrue();
        assertThat(tema.semTermoClinico()).isFalse();
    }

    @Test
    void textoSemTermoClinico() {
        when(groq.chat(anyList(), anyDouble(), anyInt())).thenThrow(new RuntimeException("timeout"));
        assertThat(extrator.extrair("quer ficar mais feliz").semTermoClinico()).isTrue();
        assertThat(extrator.extrair("  ").semTermoClinico()).isTrue();
    }
}
