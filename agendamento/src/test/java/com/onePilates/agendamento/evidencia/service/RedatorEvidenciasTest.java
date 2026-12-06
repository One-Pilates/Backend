package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.ia.client.GroqClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedatorEvidenciasTest {

    private final GroqClient groq = mock(GroqClient.class);
    private final RedatorEvidencias redator = new RedatorEvidencias(groq);
    private final List<EstudoEvidenciaDTO> estudos = List.of(
            new EstudoEvidenciaDTO(1, "Pilates for LBP", null, "PubMed", 2020, "resumo", "https://pubmed.ncbi.nlm.nih.gov/1/"),
            new EstudoEvidenciaDTO(2, "Core training", "Core artigo", "PubMed", null, null, "https://pubmed.ncbi.nlm.nih.gov/2/"));

    @Test
    void descartaSugestaoComEstudoInexistenteELinkInventado() throws Exception {
        String resposta = """
                {"resumo":"Os estudos testaram pilates.","sugestoes":[
                 {"nome":"Ponte","descricao":"d","cuidados":"c","estudo":1},
                 {"nome":"Prancha","descricao":"d","cuidados":"c","estudo":7},
                 {"nome":"Gato","descricao":"veja https://site-falso.com","cuidados":"c","estudo":null},
                 {"nome":"Respiração","descricao":"d","cuidados":"c","estudo":null}]}""";
        RedatorEvidencias.Redacao r = redator.validar(resposta, estudos, false);
        assertThat(r.resumo()).isEqualTo("Os estudos testaram pilates.");
        assertThat(r.sugestoes()).extracting("nome").containsExactly("Ponte", "Respiração");
        assertThat(r.sugestoes().get(1).estudoApoio()).isNull();
    }

    @Test
    void descartaResumoComLinkForaDosEstudos() throws Exception {
        RedatorEvidencias.Redacao r = redator.validar(
                "{\"resumo\":\"ver https://outro.com/x\",\"sugestoes\":[]}", estudos, false);
        assertThat(r.resumo()).isNull();
    }

    @Test
    void linkPermitidoComPontuacaoNoFimContinuaValido() throws Exception {
        RedatorEvidencias.Redacao r = redator.validar(
                "{\"resumo\":\"Veja (https://pubmed.ncbi.nlm.nih.gov/1/).\",\"sugestoes\":[]}", estudos, false);
        assertThat(r.resumo()).contains("pubmed.ncbi.nlm.nih.gov/1/");
    }

    @Test
    void urgenciaNaoTemSugestoesEMaximoCinco() throws Exception {
        StringBuilder sb = new StringBuilder("{\"resumo\":\"r\",\"sugestoes\":[");
        for (int i = 0; i < 8; i++) {
            sb.append(i == 0 ? "" : ",").append("{\"nome\":\"E").append(i).append("\",\"estudo\":null}");
        }
        sb.append("]}");
        assertThat(redator.validar(sb.toString(), estudos, true).sugestoes()).isEmpty();
        assertThat(redator.validar(sb.toString(), estudos, false).sugestoes()).hasSize(5);
    }

    @Test
    void falhaDaIaDevolveRedacaoVazia() {
        when(groq.chat(anyList(), anyDouble(), anyInt())).thenThrow(new RuntimeException("fora do ar"));
        RedatorEvidencias.Redacao r = redator.redigir("dor lombar", null, estudos, false);
        assertThat(r.resumo()).isNull();
        assertThat(r.sugestoes()).isEmpty();
    }
}
