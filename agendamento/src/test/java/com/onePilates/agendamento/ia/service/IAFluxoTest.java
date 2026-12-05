package com.onePilates.agendamento.ia.service;

import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.ia.client.GroqClient;
import com.onePilates.agendamento.ia.controller.IAController;
import com.onePilates.agendamento.ia.dto.IAConversaDetalheDTO;
import com.onePilates.agendamento.ia.dto.IAConversaResumoDTO;
import com.onePilates.agendamento.ia.dto.IARealizacaoDTO;
import com.onePilates.agendamento.ia.dto.IARequestDTO;
import com.onePilates.agendamento.ia.dto.IASolicitacaoDTO;
import com.onePilates.agendamento.ia.messaging.IAFilaPublisher;
import com.onePilates.agendamento.ia.messaging.IAMensagemFila;
import com.onePilates.agendamento.ia.messaging.IARealizacaoCriadaEvent;
import com.onePilates.agendamento.ia.model.IAAcao;
import com.onePilates.agendamento.ia.model.IAConversa;
import com.onePilates.agendamento.ia.model.IARealizacao;
import com.onePilates.agendamento.ia.model.StatusRealizacao;
import com.onePilates.agendamento.ia.repository.IAAcaoRepository;
import com.onePilates.agendamento.ia.repository.IAConversaRepository;
import com.onePilates.agendamento.ia.repository.IARealizacaoRepository;
import com.onePilates.agendamento.ia.tool.ContextoUsuario;
import com.onePilates.agendamento.model.Secretaria;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class IAFluxoTest {

    private IARealizacaoRepository realizacoes;
    private IAAcaoRepository acoes;
    private IAConversaRepository conversas;
    private FuncionarioRepository funcionarios;

    @BeforeEach
    void setUp() {
        realizacoes = mock(IARealizacaoRepository.class);
        acoes = mock(IAAcaoRepository.class);
        conversas = mock(IAConversaRepository.class);
        funcionarios = mock(FuncionarioRepository.class);
        when(realizacoes.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(conversas.save(any())).thenAnswer(inv -> {
            IAConversa c = inv.getArgument(0);
            if (c.getId() == null) ReflectionTestUtils.setField(c, "id", 500L);
            return c;
        });
    }

    private static IARealizacao realizacao(long id, long usuario, long conversa, String msg) {
        IARealizacao r = new IARealizacao(usuario, conversa, msg);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    private static IAConversa conversa(long id, long usuario, LocalDateTime ultimoUso) {
        IAConversa c = new IAConversa(usuario);
        ReflectionTestUtils.setField(c, "id", id);
        c.setUltimoUso(ultimoUso);
        return c;
    }

    private static Secretaria secretaria(long id) {
        Secretaria s = new Secretaria();
        s.setId(id);
        s.setNome("Marina");
        s.setEmail("sec@x.com");
        s.setRole(Role.SECRETARIA);
        return s;
    }

    // ------------------------------------------------------------------ ConversaService

    @Test
    void conversaReaproveitaContinuaOuCria() {
        ConversaService service = new ConversaService(conversas, realizacoes);
        IAConversa recente = conversa(1, 7, LocalDateTime.now().minusMinutes(5));
        IAConversa velha = conversa(2, 7, LocalDateTime.now().minusHours(2));
        IAConversa alheia = conversa(3, 99, LocalDateTime.now());

        when(conversas.findTopByUsuarioIdOrderByUltimoUsoDesc(7L)).thenReturn(Optional.of(recente));
        assertThat(service.obterOuCriar(7L, false).getId()).isEqualTo(1L);

        when(conversas.findById(2L)).thenReturn(Optional.of(velha));
        assertThat(service.obterOuCriar(7L, false, 2L).getId()).isEqualTo(2L);

        when(conversas.findById(3L)).thenReturn(Optional.of(alheia));
        assertThat(service.obterOuCriar(7L, false, 3L).getId()).isEqualTo(1L);

        when(conversas.findTopByUsuarioIdOrderByUltimoUsoDesc(7L))
                .thenReturn(Optional.of(conversa(4, 7, LocalDateTime.now().minusHours(3))));
        assertThat(service.obterOuCriar(7L, false).getId()).isEqualTo(500L);
        when(conversas.findTopByUsuarioIdOrderByUltimoUsoDesc(8L)).thenReturn(Optional.empty());
        assertThat(service.obterOuCriar(8L, false).getUsuarioId()).isEqualTo(8L);
        assertThat(service.obterOuCriar(7L, true, 1L).getUsuarioId()).isEqualTo(7L);
    }

    @Test
    void conversaRenovaEMontaHistoricoCortado() {
        ConversaService service = new ConversaService(conversas, realizacoes);
        IAConversa c = conversa(1, 7, LocalDateTime.now().minusMinutes(10));
        when(conversas.findById(1L)).thenReturn(Optional.of(c));
        service.renovar(1L);
        service.renovar(2L);
        verify(conversas, times(1)).save(c);

        IARealizacao nova = realizacao(11, 7, 1, "segunda");
        nova.concluir("x".repeat(900));
        IARealizacao antiga = realizacao(10, 7, 1, "primeira");
        antiga.concluir(null);
        when(realizacoes.findTop3ByConversaIdAndStatusOrderByIdDesc(1L, StatusRealizacao.CONCLUIDO))
                .thenReturn(List.of(nova, antiga));

        List<Map<String, Object>> h = service.historico(1L);
        assertThat(h).extracting(m -> m.get("content")).first().isEqualTo("primeira");
        assertThat(h.get(1).get("content")).isEqualTo("");
        assertThat((String) h.get(3).get("content")).hasSize(803).endsWith("...");
    }

    // ------------------------------------------------------------------ ProgressoRealizacao

    @Test
    void progressoGravaPassosEmOrdem() {
        when(acoes.countByRealizacaoId(5L)).thenReturn(2);
        when(acoes.save(any())).thenAnswer(inv -> {
            IAAcao a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 40L + a.getOrdem());
            return a;
        });
        ProgressoRealizacao progresso = new ProgressoRealizacao(5L, acoes);

        Long id = progresso.iniciar("Buscando alunos");
        assertThat(id).isEqualTo(43L);
        IAAcao salva = new IAAcao(5L, 3, "Buscando alunos");
        when(acoes.findById(43L)).thenReturn(Optional.of(salva));
        progresso.finalizar(43L, true);
        progresso.finalizar(null, false);
        assertThat(salva.getFinalizadaEm()).isNotNull();
        assertThat(ProgressoAgente.NENHUM.iniciar("x")).isNull();
        ProgressoAgente.NENHUM.finalizar(1L, true);
    }

    // ------------------------------------------------------------------ IAProcessador

    private IAProcessador processador(GroqClient groq, AgentService agente, ConversaService conversaService) {
        return new IAProcessador(realizacoes, acoes, funcionarios, conversaService, agente);
    }

    @Test
    void processadorIgnoraRealizacaoInexistenteOuJaProcessada() {
        AgentService agente = mock(AgentService.class);
        IAProcessador p = processador(mock(GroqClient.class), agente, mock(ConversaService.class));
        when(realizacoes.findById(1L)).thenReturn(Optional.empty());
        p.consumir(new IAMensagemFila(1L));

        IARealizacao concluida = realizacao(2, 7, 1, "x");
        concluida.concluir("ok");
        when(realizacoes.findById(2L)).thenReturn(Optional.of(concluida));
        p.consumir(new IAMensagemFila(2L));

        verifyNoInteractions(agente);
    }

    @Test
    void processadorMandaOPedidoNovoDiretoAoAgenteEConclui() {
        GroqClient groq = mock(GroqClient.class);
        AgentService agente = mock(AgentService.class);
        ConversaService conversaService = mock(ConversaService.class);
        IAProcessador p = processador(groq, agente, conversaService);
        IARealizacao r = realizacao(3, 7, 1, "marca aula ana");
        when(realizacoes.findById(3L)).thenReturn(Optional.of(r));
        when(funcionarios.findById(7L)).thenReturn(Optional.of(secretaria(7)));
        when(conversaService.historico(1L)).thenReturn(List.of());
        when(acoes.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(agente.executar(any(), any(), any(), any(), any())).thenReturn("Aula marcada");

        p.consumir(new IAMensagemFila(3L));

        assertThat(r.getStatus()).isEqualTo(StatusRealizacao.CONCLUIDO);
        assertThat(r.getPromptMelhorado()).isEqualTo("marca aula ana");
        verifyNoInteractions(groq);
        assertThat(r.getResposta()).isEqualTo("Aula marcada");
        ArgumentCaptor<ContextoUsuario> ctx = ArgumentCaptor.forClass(ContextoUsuario.class);
        verify(agente).executar(ctx.capture(), eq("marca aula ana"), eq("marca aula ana"), any(), any());
        assertThat(ctx.getValue().role()).isEqualTo(Role.SECRETARIA);
        verify(conversaService).renovar(1L);
    }

    @Test
    void processadorUsaAMensagemOriginalNaContinuacaoEDescartaSeCancelado() {
        GroqClient groq = mock(GroqClient.class);
        AgentService agente = mock(AgentService.class);
        ConversaService conversaService = mock(ConversaService.class);
        IAProcessador p = processador(groq, agente, conversaService);
        IARealizacao r = realizacao(4, 7, 1, "sim");
        IARealizacao cancelada = realizacao(4, 7, 1, "sim");
        cancelada.falhar("Cancelado");
        when(realizacoes.findById(4L)).thenReturn(Optional.of(r)).thenReturn(Optional.of(cancelada));
        when(funcionarios.findById(7L)).thenReturn(Optional.of(secretaria(7)));
        when(conversaService.historico(1L)).thenReturn(List.of(Map.of("role", "user", "content", "antes")));
        when(agente.executar(any(), any(), any(), any(), any())).thenReturn("feito");

        p.consumir(new IAMensagemFila(4L));

        verifyNoInteractions(groq);
        assertThat(r.getPromptMelhorado()).isEqualTo("sim");
        assertThat(r.getResposta()).isNull();
        verify(conversaService, never()).renovar(any());
    }

    @Test
    void processadorRegistraFalhas() {
        GroqClient groq = mock(GroqClient.class);
        ConversaService conversaService = mock(ConversaService.class);
        IAProcessador p = processador(groq, mock(AgentService.class), conversaService);

        IARealizacao semUsuario = realizacao(5, 70, 1, "x");
        when(realizacoes.findById(5L)).thenReturn(Optional.of(semUsuario));
        when(funcionarios.findById(70L)).thenReturn(Optional.empty());
        p.consumir(new IAMensagemFila(5L));
        assertThat(semUsuario.getStatus()).isEqualTo(StatusRealizacao.ERRO);

        AgentService agenteFora = mock(AgentService.class);
        IAProcessador comGroqFora = processador(groq, agenteFora, conversaService);
        IARealizacao groqFora = realizacao(6, 7, 1, "x");
        when(realizacoes.findById(6L)).thenReturn(Optional.of(groqFora));
        when(funcionarios.findById(7L)).thenReturn(Optional.of(secretaria(7)));
        when(conversaService.historico(1L)).thenReturn(List.of());
        when(agenteFora.executar(any(), any(), any(), any(), any())).thenThrow(new RuntimeException("Groq fora"));
        comGroqFora.consumir(new IAMensagemFila(6L));
        assertThat(groqFora.getStatus()).isEqualTo(StatusRealizacao.ERRO);
        assertThat(groqFora.getErro()).contains("Tente novamente");
    }

    // ------------------------------------------------------------------ IAFilaPublisher

    @Test
    void publisherEnviaParaAFila() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        new IAFilaPublisher(rabbit, realizacoes, "ia.queue").publicar(new IARealizacaoCriadaEvent(9L));
        verify(rabbit).convertAndSend(eq("ia.queue"), any(IAMensagemFila.class));
    }

    @Test
    void publisherSemRabbitMarcaErroOuProcessaLocalmente() throws Exception {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        doThrow(new AmqpException("fora")).when(rabbit).convertAndSend(anyString(), any(Object.class));
        IARealizacao r = realizacao(9, 7, 1, "x");
        when(realizacoes.findById(9L)).thenReturn(Optional.of(r));

        new IAFilaPublisher(rabbit, realizacoes, "ia.queue").publicar(new IARealizacaoCriadaEvent(9L));
        assertThat(r.getStatus()).isEqualTo(StatusRealizacao.ERRO);

        IAProcessador processador = mock(IAProcessador.class);
        new IAFilaPublisher(rabbit, realizacoes, "ia.queue", processador).publicar(new IARealizacaoCriadaEvent(10L));
        verify(processador, timeout(2000)).consumir(new IAMensagemFila(10L));
    }

    // ------------------------------------------------------------------ IAService

    private IAService service(ApplicationEventPublisher eventos, ConversaService conversaService) {
        return new IAService(funcionarios, realizacoes, acoes, conversas, conversaService, eventos, mock(GroqClient.class));
    }

    @Test
    void solicitarCancelaPedidosPresosEPublicaEvento() {
        ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
        ConversaService conversaService = mock(ConversaService.class);
        IAService service = service(eventos, conversaService);
        when(funcionarios.findByEmail("sec@x.com")).thenReturn(Optional.of(secretaria(7)));
        IARealizacao presa = realizacao(1, 7, 1, "antes");
        when(realizacoes.findByUsuarioIdAndStatusIn(eq(7L), any())).thenReturn(List.of(presa));
        when(conversaService.obterOuCriar(7L, false)).thenReturn(conversa(20, 7, LocalDateTime.now()));
        when(conversaService.obterOuCriar(7L, true, 21L)).thenReturn(conversa(21, 7, LocalDateTime.now()));
        when(realizacoes.save(any())).thenAnswer(inv -> {
            IARealizacao r = inv.getArgument(0);
            if (r.getId() == null) ReflectionTestUtils.setField(r, "id", 30L);
            return r;
        });

        IASolicitacaoDTO dto = service.solicitar(new IARequestDTO(7L, LocalDateTime.now(), "oi", null, null), "sec@x.com");
        assertThat(dto.realizacaoId()).isEqualTo(30L);
        assertThat(dto.conversaId()).isEqualTo(20L);
        assertThat(presa.getStatus()).isEqualTo(StatusRealizacao.ERRO);
        verify(eventos).publishEvent(new IARealizacaoCriadaEvent(30L));

        assertThat(service.solicitar(new IARequestDTO(7L, LocalDateTime.now(), "oi", true, 21L), "sec@x.com").conversaId())
                .isEqualTo(21L);
    }

    @Test
    void solicitarValidaODonoDoToken() {
        IAService service = service(mock(ApplicationEventPublisher.class), mock(ConversaService.class));
        assertThatThrownBy(() -> service.solicitar(new IARequestDTO(null, null, "x", null, null), "a"))
                .isInstanceOf(IllegalArgumentException.class);
        when(funcionarios.findByEmail("ninguem")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.solicitar(new IARequestDTO(7L, null, "x", null, null), "ninguem"))
                .hasMessageContaining("não encontrado");
        when(funcionarios.findByEmail("sec@x.com")).thenReturn(Optional.of(secretaria(7)));
        assertThatThrownBy(() -> service.solicitar(new IARequestDTO(8L, null, "x", null, null), "sec@x.com"))
                .hasMessageContaining("não corresponde");
    }

    @Test
    void consultarListarObterEExcluirConversas() {
        IAService service = service(mock(ApplicationEventPublisher.class), mock(ConversaService.class));
        when(funcionarios.findByEmail("sec@x.com")).thenReturn(Optional.of(secretaria(7)));
        IARealizacao r = realizacao(1, 7, 20, "Quero ver a agenda da semana inteira de todos os professores do estúdio");
        when(realizacoes.findById(1L)).thenReturn(Optional.of(r));
        when(realizacoes.findById(2L)).thenReturn(Optional.of(realizacao(2, 99, 20, "x")));
        when(acoes.findByRealizacaoIdOrderByOrdemAsc(1L)).thenReturn(List.of(new IAAcao(1L, 1, "Lendo")));

        IARealizacaoDTO dto = service.consultar(1L, "sec@x.com");
        assertThat(dto.acoes()).hasSize(1);
        assertThatThrownBy(() -> service.consultar(2L, "sec@x.com")).isInstanceOf(EntidadeNaoEncontradaException.class);
        assertThatThrownBy(() -> service.consultar(1L, "outro")).isInstanceOf(EntidadeNaoEncontradaException.class);

        IAConversa c20 = conversa(20, 7, LocalDateTime.now());
        IAConversa c21 = conversa(21, 7, LocalDateTime.now());
        IAConversa c22 = conversa(22, 7, LocalDateTime.now());
        when(conversas.findByUsuarioIdOrderByUltimoUsoDesc(7L)).thenReturn(List.of(c20, c21, c22));
        when(realizacoes.findByConversaIdOrderByIdAsc(20L)).thenReturn(List.of(r));
        when(realizacoes.findByConversaIdOrderByIdAsc(21L)).thenReturn(List.of());
        when(realizacoes.findByConversaIdOrderByIdAsc(22L)).thenReturn(List.of(realizacao(5, 7, 22, " ")));
        List<IAConversaResumoDTO> lista = service.listarConversas("sec@x.com");
        assertThat(lista).extracting(IAConversaResumoDTO::titulo)
                .containsExactly("Quero ver a agenda da semana inteira de todos os...", "Conversa com OneIA");

        when(conversas.findById(20L)).thenReturn(Optional.of(c20));
        when(conversas.findById(21L)).thenReturn(Optional.of(c21));
        when(conversas.findById(99L)).thenReturn(Optional.of(conversa(99, 1, LocalDateTime.now())));
        IAConversaDetalheDTO detalhe = service.obterConversa(20L, "sec@x.com");
        assertThat(detalhe.mensagens()).hasSize(1);
        assertThat(service.obterConversa(21L, "sec@x.com").titulo()).isEqualTo("Nova conversa");
        assertThatThrownBy(() -> service.obterConversa(99L, "sec@x.com")).isInstanceOf(EntidadeNaoEncontradaException.class);

        service.excluirConversa(20L, "sec@x.com");
        verify(acoes).deleteByRealizacaoIdIn(List.of(1L));
        verify(realizacoes).deleteByConversaId(20L);
        service.excluirConversa(21L, "sec@x.com");
        verify(conversas).delete(c21);
        assertThatThrownBy(() -> service.excluirConversa(99L, "sec@x.com")).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void semRepositorioDeConversasOServicoDegrada() {
        IAService service = new IAService(funcionarios, realizacoes, acoes, mock(ConversaService.class),
                mock(ApplicationEventPublisher.class));
        assertThat(service.listarConversas("x")).isEmpty();
        assertThatThrownBy(() -> service.obterConversa(1L, "x")).isInstanceOf(EntidadeNaoEncontradaException.class);
        service.excluirConversa(1L, "x");
        assertThatThrownBy(() -> service.transcreverAudio(new MockMultipartFile("a", new byte[]{1})))
                .isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ IAController

    @Test
    void controllerDelegaAoServicoETrataErros() {
        IAService service = mock(IAService.class);
        IAController controller = new IAController(service);
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("sec@x.com");
        IASolicitacaoDTO solicitacao = new IASolicitacaoDTO(1L, StatusRealizacao.PENDENTE, null, 2L);
        IARequestDTO req = new IARequestDTO(7L, LocalDateTime.now(), "oi", false, null);
        when(service.solicitar(req, "sec@x.com")).thenReturn(solicitacao);
        MockMultipartFile audio = new MockMultipartFile("audio", new byte[]{1});
        when(service.solicitarPorAudio(7L, audio, false, null, "sec@x.com")).thenReturn(solicitacao);
        when(service.transcreverAudio(audio)).thenReturn("texto");
        when(service.listarConversas("sec@x.com")).thenReturn(new ArrayList<>());

        assertThat(controller.agente(req, auth).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(controller.agentePorAudio(audio, 7L, false, null, auth).getBody()).isEqualTo(solicitacao);
        assertThat(controller.transcrever(audio).getBody()).containsEntry("texto", "texto");
        controller.consultar(1L, auth);
        assertThat(controller.listarConversas(auth).getBody()).isEmpty();
        controller.obterConversa(2L, auth);
        assertThat(controller.excluirConversa(2L, auth).getBody()).containsEntry("conversaExcluida", 2L);
        verify(service).excluirConversa(2L, "sec@x.com");

        ResponseEntity<Map<String, String>> bad = controller.handleBadRequest(new OperacaoInvalidaException("ruim"));
        assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.handleBadRequest(new IllegalArgumentException()).getBody().get("erro"))
                .contains("Solicitação inválida");
        assertThat(controller.handleNotFound(new EntidadeNaoEncontradaException("sumiu")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller.handleNotFound(new EntidadeNaoEncontradaException(null)).getBody().get("erro"))
                .isEqualTo("Recurso não encontrado.");
        assertThat(controller.handleGeneralError(new RuntimeException()).getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(controller.handleGeneralError(new RuntimeException("x")).getBody().get("erro")).isEqualTo("x");
    }
}
