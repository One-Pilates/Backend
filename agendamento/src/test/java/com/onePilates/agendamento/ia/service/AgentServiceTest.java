package com.onePilates.agendamento.ia.service;

import com.onePilates.agendamento.exception.ValidacaoMultiplaException;
import com.onePilates.agendamento.ia.client.GroqClient;
import com.onePilates.agendamento.ia.tool.ContextoUsuario;
import com.onePilates.agendamento.ia.tool.FerramentaIA;
import com.onePilates.agendamento.ia.tool.FerramentaRegistry;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class AgentServiceTest {

    private static final ContextoUsuario ADMIN = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "oi");
    private static final ContextoUsuario PROF = new ContextoUsuario(2L, "Prof", Role.PROFESSOR, "oi");

    private GroqClient groq;
    private ProgressoFalso progresso;

    /** Registra os passos para conferir o que o usuário veria na tela. */
    static class ProgressoFalso implements ProgressoAgente {
        final List<String> iniciados = new ArrayList<>();
        final List<Boolean> resultados = new ArrayList<>();

        @Override
        public Long iniciar(String descricao) {
            iniciados.add(descricao);
            return (long) iniciados.size();
        }

        @Override
        public void finalizar(Long acaoId, boolean sucesso) {
            resultados.add(sucesso);
        }
    }

    private static FerramentaIA ferramenta(String nome, Set<Role> roles,
                                           BiFunction<Map<String, Object>, ContextoUsuario, Object> acao) {
        return new FerramentaIA() {
            @Override public String nome() { return nome; }
            @Override public String descricao() { return "teste"; }
            @Override public Map<String, Object> parametros() { return Map.of("type", "object"); }
            @Override public Set<Role> rolesPermitidas() { return roles; }
            @Override public Object executar(Map<String, Object> a, ContextoUsuario u) { return acao.apply(a, u); }
        };
    }

    private static Map<String, Object> chamada(String id, String nome, Object argumentos) {
        Map<String, Object> function = new HashMap<>();
        function.put("name", nome);
        function.put("arguments", argumentos);
        return Map.of("id", id, "function", function);
    }

    private static Map<String, Object> pedeTools(Map<String, Object>... calls) {
        Map<String, Object> r = new HashMap<>();
        r.put("role", "assistant");
        r.put("tool_calls", List.of(calls));
        return r;
    }

    private static Map<String, Object> texto(String conteudo) {
        Map<String, Object> r = new HashMap<>();
        r.put("role", "assistant");
        r.put("content", conteudo);
        return r;
    }

    private AgentService agente(FerramentaIA... tools) {
        return new AgentService(groq, new FerramentaRegistry(List.of(tools)));
    }

    @BeforeEach
    void setUp() {
        groq = mock(GroqClient.class);
        progresso = new ProgressoFalso();
    }

    @Test
    void respondeDiretoQuandoOModeloNaoPedeFerramentas() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt())).thenReturn(texto("  Olá!  "));
        AgentService agente = agente(ferramenta("listar", EnumSet.allOf(Role.class), (a, u) -> List.of()));

        List<Map<String, Object>> historico = List.of(Map.of("role", "user", "content", "antes"));
        String r = agente.executar(ADMIN, "oi", "oi", historico, progresso);

        assertThat(r).isEqualTo("Olá!");
        assertThat(progresso.iniciados).containsExactly("Analisando o seu pedido");
        ArgumentCaptor<List<Map<String, Object>>> msgs = ArgumentCaptor.forClass(List.class);
        verify(groq).chatComTools(msgs.capture(), any(), anyDouble(), anyInt());
        assertThat(msgs.getValue()).hasSize(3);
        assertThat((String) msgs.getValue().get(0).get("content")).contains("Usuário atual: Admin");
        assertThat((String) msgs.getValue().get(2).get("content")).isEqualTo("PEDIDO ORIGINAL: oi");
    }

    @Test
    void executaFerramentasEDevolveARespostaFinal() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(
                        chamada("c1", "buscar_alunos", "{\"nome\":\"Ana\"}"),
                        chamada("c2", "criar_agendamento", ""),
                        chamada("c3", "inexistente", null)))
                .thenReturn(texto("Pronto"));
        AgentService agente = agente(
                ferramenta("buscar_alunos", EnumSet.allOf(Role.class), (a, u) -> Map.of("alunos", List.of(a.get("nome")))),
                ferramenta("criar_agendamento", EnumSet.allOf(Role.class), (a, u) -> Map.of("sucesso", true)));

        String r = agente.executar(ADMIN, "marque", "marque a aula da Ana", List.of(), progresso);

        assertThat(r).isEqualTo("Pronto");
        assertThat(progresso.iniciados).containsExactly("Analisando o seu pedido", "Buscando alunos",
                "Criando o agendamento", "Executando inexistente", "Analisando os resultados");
        assertThat(progresso.resultados).containsExactly(true, true, true, false, true);

        ArgumentCaptor<List<Map<String, Object>>> msgs = ArgumentCaptor.forClass(List.class);
        verify(groq, times(2)).chatComTools(msgs.capture(), any(), anyDouble(), anyInt());
        List<Map<String, Object>> segunda = msgs.getAllValues().get(1);
        assertThat((String) segunda.get(1).get("content")).contains("PEDIDO REESCRITO");
        assertThat(segunda).filteredOn(m -> "tool".equals(m.get("role")))
                .extracting(m -> m.get("content"))
                .containsExactly("{\"alunos\":[\"Ana\"]}", "{\"sucesso\":true}", "{\"erro\":\"Ferramenta inexistente: inexistente\"}");
    }

    @Test
    void bloqueiaFerramentaForaDoPerfilETrataErros() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(
                        chamada("c1", "so_admin", "{}"),
                        chamada("c2", "recusa", "{}"),
                        chamada("c3", "quebra", "{}"),
                        chamada("c4", "quebra", "{json invalido")))
                .thenReturn(texto("ok"));
        AgentService agente = agente(
                ferramenta("so_admin", EnumSet.of(Role.ADMINISTRADOR), (a, u) -> Map.of("sucesso", true)),
                ferramenta("recusa", EnumSet.allOf(Role.class), (a, u) -> {
                    throw new ValidacaoMultiplaException(List.of("sala ocupada"));
                }),
                ferramenta("quebra", EnumSet.allOf(Role.class), (a, u) -> {
                    throw new IllegalStateException("falhou");
                }));

        agente.executar(PROF, "x", "x", List.of(), progresso);

        ArgumentCaptor<List<Map<String, Object>>> msgs = ArgumentCaptor.forClass(List.class);
        verify(groq, times(2)).chatComTools(msgs.capture(), any(), anyDouble(), anyInt());
        List<Object> resultados = msgs.getAllValues().get(1).stream()
                .filter(m -> "tool".equals(m.get("role"))).map(m -> m.get("content")).toList();
        assertThat((String) resultados.get(0)).contains("Permissão negada");
        assertThat((String) resultados.get(1)).contains("O sistema recusou").contains("sala ocupada");
        assertThat((String) resultados.get(2)).contains("falhou");
        assertThat((String) resultados.get(3)).startsWith("{\"erro\"");
        // o professor recebe só as definições permitidas ao perfil
        ArgumentCaptor<List<Map<String, Object>>> defs = ArgumentCaptor.forClass(List.class);
        verify(groq, times(2)).chatComTools(any(), defs.capture(), anyDouble(), anyInt());
        assertThat(defs.getAllValues().get(0)).hasSize(2);
    }

    @Test
    void falhaDoModeloAntesDeQualquerAcaoPropagaOErro() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt())).thenThrow(new RuntimeException("Groq fora"));
        AgentService agente = agente();

        assertThatThrownBy(() -> agente.executar(ADMIN, "x", "x", List.of(), progresso))
                .hasMessage("Groq fora");
        assertThat(progresso.resultados).containsExactly(false);
    }

    @Test
    void falhaDoModeloDepoisDeUmaAcaoInformaQueAAcaoFoiFeita() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(chamada("c1", "criar", "{}")))
                .thenThrow(new RuntimeException("timeout"));
        AgentService agente = agente(ferramenta("criar", EnumSet.allOf(Role.class), (a, u) -> Map.of("sucesso", true)));

        assertThat(agente.executar(ADMIN, "x", "x", List.of(), progresso))
                .isEqualTo("Consegui executar a ação, mas não consegui gerar a resposta final.");
    }

    @Test
    void respostaVaziaPedeUmResumoSemFerramentas() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(texto(null));
        doReturn(texto("Resumo final")).when(groq).chatComTools(any(), isNull(), anyDouble(), anyInt());
        AgentService agente = agente(ferramenta("t", EnumSet.allOf(Role.class), (a, u) -> "x"));

        assertThat(agente.executar(ADMIN, "x", "x", List.of(), progresso)).isEqualTo("Resumo final");
    }

    @Test
    void respostaVaziaSemRecuperacaoUsaMensagemPadrao() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(chamada("c1", "criar", "{}")))
                .thenReturn(texto("   "));
        doReturn(texto("")).when(groq).chatComTools(any(), isNull(), anyDouble(), anyInt());
        AgentService comAcao = agente(ferramenta("criar", EnumSet.allOf(Role.class), (a, u) -> Map.of("sucesso", true)));
        assertThat(comAcao.executar(ADMIN, "x", "x", List.of(), progresso))
                .isEqualTo("Consegui executar a ação, mas não consegui gerar a resposta final.");

        GroqClient outro = mock(GroqClient.class);
        when(outro.chatComTools(any(), any(), anyDouble(), anyInt())).thenReturn(texto(""));
        doThrow(new RuntimeException("caiu")).when(outro).chatComTools(any(), isNull(), anyDouble(), anyInt());
        AgentService semAcao = new AgentService(outro, new FerramentaRegistry(List.of(
                ferramenta("t", EnumSet.allOf(Role.class), (a, u) -> "x"))));
        assertThat(semAcao.executar(ADMIN, "x", "x", List.of(), ProgressoAgente.NENHUM))
                .startsWith("Não consegui montar uma resposta");
    }

    @Test
    void paraNoLimiteDePassos() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenAnswer(inv -> pedeTools(chamada("c", "consulta", "{}")));
        AgentService agente = agente(ferramenta("consulta", EnumSet.allOf(Role.class),
                (a, u) -> Map.of("texto", "x".repeat(400))));

        assertThat(agente.executar(ADMIN, "x", "x", List.of(), progresso))
                .isEqualTo("Não consegui concluir o pedido dentro do limite de passos.");
        verify(groq, times(12)).chatComTools(any(), any(), anyDouble(), anyInt());
    }

    @Test
    void chamadaSemFunctionTemNomeDesconhecido() {
        Map<String, Object> semFunction = Map.of("id", "c1");
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(semFunction))
                .thenReturn(texto("fim"));
        AgentService agente = agente();

        assertThat(agente.executar(ADMIN, "x", "x", List.of(), progresso)).isEqualTo("fim");
        assertThat(progresso.iniciados).contains("Executando ?");
        assertThat(DescricaoAcoes.da("dashboard_geral")).isEqualTo("Montando o dashboard geral");
    }

    @Test
    void resultadoGrandeVaiCortadoParaOModeloECom413EncurtaETentaDeNovo() {
        String grande = "x".repeat(AgentService.LIMITE_RESULTADO + 500);
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenReturn(pedeTools(chamada("c1", "listar", "{}")))
                .thenThrow(new RuntimeException("API da Groq retornou erro 413: Request too large"))
                .thenReturn(texto("Aqui estão"));
        AgentService agente = agente(ferramenta("listar", EnumSet.allOf(Role.class), (a, u) -> Map.of("dados", grande)));

        String r = agente.executar(ADMIN, "aulas da semana", "aulas da semana", List.of(), progresso);

        assertThat(r).isEqualTo("Aqui estão");
        ArgumentCaptor<List<Map<String, Object>>> msgs = ArgumentCaptor.forClass(List.class);
        verify(groq, times(3)).chatComTools(msgs.capture(), any(), anyDouble(), anyInt());
        String enviado = (String) msgs.getAllValues().get(2).stream()
                .filter(m -> "tool".equals(m.get("role"))).findFirst().orElseThrow().get("content");
        assertThat(enviado).startsWith("{\"dados\":\"xxx").contains("RESULTADO CORTADO: mostrados "
                + AgentService.LIMITE_RESULTADO_413);
    }

    @Test
    void erroQueNaoE413OuSemNadaParaEncurtarPropaga() {
        when(groq.chatComTools(any(), any(), anyDouble(), anyInt()))
                .thenThrow(new RuntimeException("API da Groq retornou erro 413: grande"));
        AgentService agente = agente(ferramenta("listar", EnumSet.allOf(Role.class), (a, u) -> List.of()));
        assertThatThrownBy(() -> agente.executar(ADMIN, "oi", "oi", List.of(), progresso)).hasMessageContaining("413");

        assertThat(AgentService.limitar(null, 10)).isNull();
        assertThat(AgentService.limitar("curto", 10)).isEqualTo("curto");
        List<Map<String, Object>> msgs = new java.util.ArrayList<>(List.of(Map.of("role", "tool", "content", "pequeno"),
                Map.of("role", "user", "content", "y".repeat(5000))));
        assertThat(AgentService.encurtarResultados(msgs)).isFalse();
    }
}
