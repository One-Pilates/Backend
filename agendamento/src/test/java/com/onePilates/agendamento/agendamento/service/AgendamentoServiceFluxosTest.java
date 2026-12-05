package com.onePilates.agendamento.agendamento.service;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.dto.AgendamentoResponseDTO;
import com.onePilates.agendamento.agendamento.observer.AgendamentoNotifier;
import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.validator.AgendamentoValidator;
import com.onePilates.agendamento.aluno.dto.AlunoAgendamentoResponseDTO;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.email.dto.EmailRequestDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.exception.ConflitoHorarioException;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.exception.ValidacaoMultiplaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.StatusPresenca;
import com.onePilates.agendamento.model.enums.TipoEmail;
import com.onePilates.agendamento.pacote.service.PacoteAulaService;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.sala.repository.SalaRepository;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Consultas, criação direta, atualização com troca de professor, exclusão, presenças e observações. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AgendamentoServiceFluxosTest {

    @Mock
    private AgendamentoRepository agendamentoRepository;
    @Mock
    private ProfessorRepository professorRepository;
    @Mock
    private SalaRepository salaRepository;
    @Mock
    private EspecialidadeRepository especialidadeRepository;
    @Mock
    private AlunoRepository alunoRepository;
    @Mock
    private AgendamentoNotifier notifier;
    @Mock
    private AgendamentoAlunoRepository agendamentoAlunoRepository;
    @Mock
    private AgendamentoValidator agendamentoValidator;
    @Mock
    private RabbitMQProducer rabbitMQ;
    @Mock
    private PacoteAulaService pacoteService;

    @Mock

    private com.onePilates.agendamento.notificacao.service.NotificacaoService notificacaoService;
    @Mock
    private com.onePilates.agendamento.ausencia.conflito.RegistroConflitos registroConflitos;


    @InjectMocks
    private AgendamentoService service;

    private Aluno ana;
    private Aluno bia;
    private Especialidade pilates;
    private Professor mariana;
    private Professor joao;
    private Sala sala1;
    private Sala sala2;
    private LocalDateTime futuro;

    @BeforeEach
    void setUp() {
        ana = Fixtures.aluno(1L, "Ana", "ana@teste.com");
        bia = Fixtures.aluno(2L, "Bia", "bia@teste.com");
        pilates = Fixtures.especialidade(10L, "Pilates");
        mariana = Fixtures.professor(5L, "Mariana");
        joao = Fixtures.professor(6L, "João");
        sala1 = Fixtures.sala(7L, "Sala 1");
        sala2 = Fixtures.sala(8L, "Sala 2");
        futuro = LocalDateTime.now().plusDays(3).withHour(10).withMinute(0).withSecond(0).withNano(0);
    }

    private Agendamento aula(Long id, Professor professor, Sala sala, LocalDateTime dataHora, Aluno... alunos) {
        Agendamento aula = Fixtures.aula(id, dataHora, pilates, professor, sala);
        for (Aluno aluno : alunos) {
            Fixtures.vincular(aula, aluno);
        }
        return aula;
    }

    private AgendamentoDTO dto(Long... alunoIds) {
        AgendamentoDTO dto = new AgendamentoDTO();
        dto.setDataHora(futuro.withMinute(37).withSecond(12));
        dto.setProfessorId(5L);
        dto.setSalaId(7L);
        dto.setEspecialidadeId(10L);
        dto.setAlunoIds(new HashSet<>(List.of(alunoIds)));
        return dto;
    }

    private void salvarDevolvendoOMesmo() {
        when(agendamentoRepository.save(any(Agendamento.class))).thenAnswer(inv -> {
            Agendamento a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(99L);
            }
            when(agendamentoRepository.findById(a.getId())).thenReturn(Optional.of(a));
            return a;
        });
    }

    private List<EmailRequestDTO> emails() {
        ArgumentCaptor<EmailRequestDTO> captor = ArgumentCaptor.forClass(EmailRequestDTO.class);
        verify(rabbitMQ, org.mockito.Mockito.atLeast(0)).enviarPraFilaDeEmails(captor.capture());
        return captor.getAllValues();
    }

    // ---------- criarAgendamento / criarAgendamentoAbsoluto ----------

    @Test
    void criar_comErrosDeValidacaoLancaValidacaoMultipla() {
        when(agendamentoValidator.validarCriacaoListandoErros(any())).thenReturn(List.of("Sala ocupada"));

        assertThrows(ValidacaoMultiplaException.class, () -> service.criarAgendamento(dto(1L)));
        verify(agendamentoRepository, never()).save(any());
    }

    @Test
    void criarAbsoluto_salvaNormalizaHoraENotificaProfessor() {
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(especialidadeRepository.findById(10L)).thenReturn(Optional.of(pilates));
        when(alunoRepository.findAllById(any())).thenReturn(List.of(ana));
        salvarDevolvendoOMesmo();

        Agendamento criado = service.criarAgendamentoAbsoluto(dto(1L));

        assertEquals(0, criado.getDataHora().getMinute());
        assertEquals(0, criado.getDataHora().getSecond());
        verify(pacoteService).debitar(any(AgendamentoAluno.class));
        verify(notifier).notificarTodos(criado);
        verify(agendamentoValidator, never()).validarCriacaoListandoErros(any());
    }

    @Test
    void criarAbsoluto_professorSemNotificacaoNaoNotifica() {
        mariana.setNotificacaoAtiva(false);
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(especialidadeRepository.findById(10L)).thenReturn(Optional.of(pilates));
        when(alunoRepository.findAllById(any())).thenReturn(List.of());
        salvarDevolvendoOMesmo();

        AgendamentoDTO semAlunos = dto();
        semAlunos.setDataHora(null);
        service.criarAgendamentoAbsoluto(semAlunos);

        verify(notifier, never()).notificarTodos(any());
        verify(pacoteService, never()).debitar(any());
    }

    @Test
    void criarAbsoluto_entidadesAusentesLancamNaoEncontrada() {
        when(professorRepository.findById(5L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.criarAgendamentoAbsoluto(dto(1L)));

        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        when(salaRepository.findById(7L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.criarAgendamentoAbsoluto(dto(1L)));

        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(especialidadeRepository.findById(10L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.criarAgendamentoAbsoluto(dto(1L)));

        when(especialidadeRepository.findById(10L)).thenReturn(Optional.of(pilates));
        when(alunoRepository.findAllById(any())).thenReturn(List.of(ana));
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.criarAgendamentoAbsoluto(dto(1L, 2L)));
    }

    @Test
    void criarAbsoluto_erroInesperadoEPropagado() {
        when(professorRepository.findById(5L)).thenThrow(new IllegalStateException("banco fora"));
        assertThrows(IllegalStateException.class, () -> service.criarAgendamentoAbsoluto(dto(1L)));
    }

    // ---------- consultas ----------

    @Test
    void buscarPorProfessor_mapeiaParaDTO() {
        when(agendamentoRepository.findByProfessorId(5L)).thenReturn(List.of(aula(1L, mariana, sala1, futuro, ana)));

        List<AgendamentoResponseDTO> lista = service.buscarAgendamentosPorIdProfessor(5L);

        assertEquals(1, lista.size());
        assertEquals("Mariana", lista.get(0).getProfessor());
        assertEquals("Sala 1", lista.get(0).getSala());
    }

    @Test
    void buscarPorSala_validaSalaEListaVazia() {
        when(salaRepository.findById(7L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdSala(7L));

        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(agendamentoRepository.findBySalaId(7L)).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdSala(7L));

        when(agendamentoRepository.findBySalaId(7L)).thenReturn(List.of(aula(1L, mariana, sala1, futuro)));
        assertEquals(1, service.buscarAgendamentosPorIdSala(7L).size());
    }

    @Test
    void buscarPorSalaEProfessor_validaParametros() {
        assertThrows(IllegalArgumentException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(null, 5L));
        assertThrows(IllegalArgumentException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, null));

        when(salaRepository.findById(7L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 5L));

        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(professorRepository.findById(5L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 5L));
    }

    @Test
    void buscarPorSalaEProfessor_comProfessor() {
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));

        when(agendamentoRepository.findByProfessorId(5L)).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 5L));

        when(agendamentoRepository.findByProfessorId(5L)).thenReturn(List.of(aula(1L, mariana, sala2, futuro)));
        RuntimeException e = assertThrows(RuntimeException.class,
                () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 5L));
        assertTrue(e.getMessage().contains("Mariana"));

        when(agendamentoRepository.findByProfessorId(5L)).thenReturn(List.of(
                aula(1L, mariana, sala2, futuro), aula(2L, mariana, sala1, futuro.plusHours(1))));
        List<AgendamentoResponseDTO> lista = service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 5L);
        assertEquals(1, lista.size());
        assertEquals(2L, lista.get(0).getId());
    }

    @Test
    void buscarPorSalaEProfessor_todosOsProfessores() {
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));

        when(agendamentoRepository.findAll()).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 0L));

        when(agendamentoRepository.findAll()).thenReturn(List.of(aula(1L, joao, sala2, futuro)));
        assertThrows(RuntimeException.class, () -> service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 0L));

        when(agendamentoRepository.findAll()).thenReturn(List.of(
                aula(1L, joao, sala1, futuro), aula(2L, mariana, sala1, futuro.plusHours(2))));
        assertEquals(2, service.buscarAgendamentosPorIdsDeSalaEProfessor(7L, 0L).size());
        verify(professorRepository, never()).findById(anyLong());
    }

    @Test
    void listarTodos_eBuscarPorId() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findAll()).thenReturn(List.of(a));
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(agendamentoRepository.findById(2L)).thenReturn(Optional.empty());

        assertEquals(1, service.listarTodosDTO().size());
        assertEquals(1L, service.buscarPorIdDTO(1L).getId());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.buscarPorIdDTO(2L));
    }

    @Test
    void avisosDePacotePorId_buscaAAulaEConsultaOPacote() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(pacoteService.avisosDeExcedente(a.getAgendamentoAlunos())).thenReturn(List.of("Ana além do pacote"));

        assertEquals(List.of("Ana além do pacote"), service.avisosDePacote(1L));
    }

    @Test
    void toResponseDTO_usaObservacaoDaAulaOuDoAlunoELimitacoes() {
        Agendamento a = Fixtures.aula(1L, futuro, pilates, mariana, sala1);
        AgendamentoAluno vAna = Fixtures.vincular(a, ana);
        vAna.setObservacao("Dor no ombro hoje");
        ana.setObservacao("Hérnia");
        ana.setAlunoComLimitacoesFisicas(true);
        ana.setFoto("alunos/1/foto-abc.png");
        AgendamentoAluno vBia = Fixtures.vincular(a, bia);
        vBia.setObservacao("   ");
        bia.setObservacao("Joelho");
        Aluno caio = Fixtures.aluno(3L, "Caio", "caio@teste.com");
        Fixtures.vincular(a, caio);

        Map<Long, AlunoAgendamentoResponseDTO> porId = new LinkedHashMap<>();
        service.toResponseDTO(a).getAlunos().forEach(d -> porId.put(d.getId(), d));

        assertEquals("Dor no ombro hoje", porId.get(1L).getObservacao());
        assertTrue(porId.get(1L).getAlunoComLimitacoesFisicas());
        assertEquals("Joelho", porId.get(2L).getObservacao());
        assertFalse(porId.get(2L).getAlunoComLimitacoesFisicas());
        assertNull(porId.get(3L).getObservacao());
        assertEquals("alunos/1/foto-abc.png", porId.get(1L).getFoto());
        assertNull(porId.get(2L).getFoto());
    }

    // ---------- validação dupla (double-check) ----------

    @Test
    void validarConflitosAntesDeSalvar_cobreProfessorSalaEAlunos() {
        AgendamentoDTO d = dto(1L, 2L);
        d.setDataHora(futuro);

        when(agendamentoRepository.existsByProfessorIdAndDataHora(5L, futuro)).thenReturn(true);
        assertThrows(ConflitoHorarioException.class,
                () -> ReflectionTestUtils.invokeMethod(service, "validarConflitosAntesDeSalvar", d));

        when(agendamentoRepository.existsByProfessorIdAndDataHora(5L, futuro)).thenReturn(false);
        when(agendamentoRepository.existsBySalaIdAndDataHora(7L, futuro)).thenReturn(true);
        assertThrows(ConflitoHorarioException.class,
                () -> ReflectionTestUtils.invokeMethod(service, "validarConflitosAntesDeSalvar", d));

        when(agendamentoRepository.existsBySalaIdAndDataHora(7L, futuro)).thenReturn(false);
        when(alunoRepository.findAllById(any())).thenReturn(List.of(ana, bia));
        when(agendamentoRepository.findAgendamentosByAlunoAndDataHora(ana, futuro))
                .thenReturn(List.of(aula(50L, joao, sala2, futuro)));
        when(agendamentoRepository.findAgendamentosByAlunoAndDataHora(bia, futuro)).thenReturn(List.of());
        ConflitoHorarioException e = assertThrows(ConflitoHorarioException.class,
                () -> ReflectionTestUtils.invokeMethod(service, "validarConflitosAntesDeSalvar", d));
        assertTrue(e.getMessage().contains("Ana"));
        assertFalse(e.getMessage().contains("Bia"));

        when(agendamentoRepository.findAgendamentosByAlunoAndDataHora(ana, futuro)).thenReturn(List.of());
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(service, "validarConflitosAntesDeSalvar", d));

        AgendamentoDTO semAlunos = dto();
        semAlunos.setDataHora(futuro);
        semAlunos.setAlunoIds(null);
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(service, "validarConflitosAntesDeSalvar", semAlunos));
    }

    // ---------- atualizarAgendamento ----------

    @Test
    void atualizar_trocaDeProfessorAvisaOAntigoEONovo() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(professorRepository.findById(6L)).thenReturn(Optional.of(joao));
        when(salaRepository.findById(8L)).thenReturn(Optional.of(sala2));
        salvarDevolvendoOMesmo();

        AgendamentoDTO mudanca = new AgendamentoDTO();
        mudanca.setProfessorId(6L);
        mudanca.setSalaId(8L);
        AgendamentoResponseDTO resp = service.atualizarAgendamento(1L, mudanca);

        assertEquals("João", resp.getProfessor());
        assertEquals("Sala 2", resp.getSala());
        List<EmailRequestDTO> enviados = emails();
        assertEquals(2, enviados.size());
        assertEquals(TipoEmail.AULA_CANCELADA, enviados.get(0).getTypeEmail());
        assertEquals("prof5@teste.com", enviados.get(0).getDestinatario());
        assertEquals(TipoEmail.AULA_CRIADA, enviados.get(1).getTypeEmail());
        assertEquals("prof6@teste.com", enviados.get(1).getDestinatario());
    }

    @Test
    void atualizar_trocaDeProfessorSemNotificacaoNaoEnviaEmail() {
        mariana.setNotificacaoAtiva(false);
        joao.setNotificacaoAtiva(null);
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(professorRepository.findById(6L)).thenReturn(Optional.of(joao));
        salvarDevolvendoOMesmo();

        AgendamentoDTO mudanca = new AgendamentoDTO();
        mudanca.setProfessorId(6L);
        service.atualizarAgendamento(1L, mudanca);

        verify(rabbitMQ, never()).enviarPraFilaDeEmails(any());
    }

    @Test
    void atualizar_mesmoProfessorEnviaAulaAtualizada() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        salvarDevolvendoOMesmo();

        AgendamentoDTO mudanca = new AgendamentoDTO();
        mudanca.setProfessorId(5L);
        mudanca.setDataHora(futuro.plusHours(2).withMinute(45));
        AgendamentoResponseDTO resp = service.atualizarAgendamento(1L, mudanca);

        assertEquals(futuro.plusHours(2), resp.getDataHora());
        List<EmailRequestDTO> enviados = emails();
        assertEquals(1, enviados.size());
        assertEquals(TipoEmail.AULA_ATUALIZADA, enviados.get(0).getTypeEmail());
    }

    @Test
    void atualizar_professorSemNotificacaoNaoEnviaAulaAtualizada() {
        mariana.setNotificacaoAtiva(false);
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        salvarDevolvendoOMesmo();

        service.atualizarAgendamento(1L, new AgendamentoDTO());

        verify(rabbitMQ, never()).enviarPraFilaDeEmails(any());
    }

    @Test
    void atualizar_entidadesAusentesLancamNaoEncontrada() {
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.atualizarAgendamento(1L, new AgendamentoDTO()));

        Agendamento a = aula(2L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(2L)).thenReturn(Optional.of(a));

        AgendamentoDTO prof = new AgendamentoDTO();
        prof.setProfessorId(77L);
        when(professorRepository.findById(77L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.atualizarAgendamento(2L, prof));

        AgendamentoDTO sala = new AgendamentoDTO();
        sala.setSalaId(77L);
        when(salaRepository.findById(77L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.atualizarAgendamento(2L, sala));

        AgendamentoDTO esp = new AgendamentoDTO();
        esp.setEspecialidadeId(77L);
        when(especialidadeRepository.findById(77L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.atualizarAgendamento(2L, esp));
    }

    @Test
    void atualizar_erroInesperadoEPropagado() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(agendamentoRepository.save(any())).thenThrow(new IllegalStateException("falha"));

        assertThrows(IllegalStateException.class, () -> service.atualizarAgendamento(1L, new AgendamentoDTO()));
    }

    // ---------- excluirAgendamento ----------

    @Test
    void excluir_inexistenteLancaNaoEncontrada() {
        when(agendamentoRepository.existsById(1L)).thenReturn(false);

        assertThrows(EntidadeNaoEncontradaException.class, () -> service.excluirAgendamento(1L));
        verify(agendamentoRepository, never()).deleteById(any());
    }

    @Test
    void excluir_avisaOProfessorEApagaAAula() {
        bia.setNotificacaoAtiva(false);
        Agendamento a = aula(1L, mariana, sala1, futuro, bia);
        when(agendamentoRepository.existsById(1L)).thenReturn(true);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));

        service.excluirAgendamento(1L);

        List<EmailRequestDTO> enviados = emails();
        assertEquals(1, enviados.size());
        assertEquals(TipoEmail.AULA_CANCELADA, enviados.get(0).getTypeEmail());
        verify(agendamentoRepository).deleteById(1L);
    }

    @Test
    void excluir_erroInesperadoEPropagado() {
        when(agendamentoRepository.existsById(1L)).thenThrow(new IllegalStateException("falha"));
        assertThrows(IllegalStateException.class, () -> service.excluirAgendamento(1L));
    }

    // ---------- registrarPresencas ----------

    @Test
    void presencas_antesDaAulaNaoPode() {
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(aula(1L, mariana, sala1, futuro, ana)));

        assertThrows(OperacaoInvalidaException.class,
                () -> service.registrarPresencas(1L, Map.of(1L, StatusPresenca.PRESENTE)));
    }

    @Test
    void presencas_alunoDeForaDaAulaNaoPode() {
        Agendamento passada = aula(1L, mariana, sala1, LocalDateTime.now().minusDays(1), ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(passada));

        assertThrows(OperacaoInvalidaException.class,
                () -> service.registrarPresencas(1L, Map.of(9L, StatusPresenca.FALTA)));
        verify(agendamentoAlunoRepository, never()).save(any());
    }

    @Test
    void presencas_registraOStatusDeCadaAluno() {
        Agendamento passada = Fixtures.aula(1L, LocalDateTime.now().minusDays(1), pilates, mariana, sala1);
        AgendamentoAluno vAna = Fixtures.vincular(passada, ana);
        AgendamentoAluno vBia = Fixtures.vincular(passada, bia);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(passada));

        service.registrarPresencas(1L, Map.of(1L, StatusPresenca.PRESENTE, 2L, StatusPresenca.FALTA));

        assertEquals(StatusPresenca.PRESENTE, vAna.getStatusPresenca());
        assertEquals(StatusPresenca.FALTA, vBia.getStatusPresenca());
        verify(agendamentoAlunoRepository, times(2)).save(any(AgendamentoAluno.class));
    }

    @Test
    void presencas_erroInesperadoEPropagado() {
        when(agendamentoRepository.findById(1L)).thenThrow(new IllegalStateException("falha"));
        assertThrows(IllegalStateException.class,
                () -> service.registrarPresencas(1L, Map.of(1L, StatusPresenca.PRESENTE)));
    }

    // ---------- atualizarObservacaoAluno ----------

    @Test
    void observacao_salvaNoVinculoDoAluno() {
        Agendamento a = Fixtures.aula(1L, futuro, pilates, mariana, sala1);
        AgendamentoAluno vAna = Fixtures.vincular(a, ana);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));

        service.atualizarObservacaoAluno(1L, 1L, "Evitar flexão de tronco");

        assertEquals("Evitar flexão de tronco", vAna.getObservacao());
        verify(agendamentoAlunoRepository).save(vAna);
    }

    @Test
    void observacao_alunoForaDaAulaLancaNaoEncontrada() {
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(aula(1L, mariana, sala1, futuro, ana)));

        assertThrows(EntidadeNaoEncontradaException.class,
                () -> service.atualizarObservacaoAluno(1L, 2L, "x"));
        verify(agendamentoAlunoRepository, never()).save(any());
    }

    @Test
    void criar_recarregaComMesmoObjetoQuandoProfessorSemNotificacao() {
        mariana.setNotificacaoAtiva(null);
        when(agendamentoValidator.validarCriacaoListandoErros(any())).thenReturn(List.of());
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(especialidadeRepository.findById(10L)).thenReturn(Optional.of(pilates));
        when(alunoRepository.findAllById(any())).thenReturn(List.of(ana));
        salvarDevolvendoOMesmo();

        Agendamento criado = service.criarAgendamento(dto(1L));

        assertSame(criado, agendamentoRepository.findById(99L).orElseThrow());
        verify(notifier, never()).notificarTodos(any());
        verify(pacoteService).debitar(any());
        verify(rabbitMQ).enviarPraFilaDeEmails(any());
        verify(agendamentoValidator, never()).validar(any(), eq(99L));
        Set<Long> ids = criado.getAgendamentoAlunos().stream().map(v -> v.getAluno().getId())
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of(1L), ids);
    }

    @Test
    void criarSolicitado_avisaComoSolicitacaoConfirmada() {
        when(agendamentoValidator.validarCriacaoListandoErros(any())).thenReturn(List.of());
        when(professorRepository.findById(5L)).thenReturn(Optional.of(mariana));
        when(salaRepository.findById(7L)).thenReturn(Optional.of(sala1));
        when(especialidadeRepository.findById(10L)).thenReturn(Optional.of(pilates));
        when(alunoRepository.findAllById(any())).thenReturn(List.of(ana));
        salvarDevolvendoOMesmo();

        Agendamento criado = service.criarAgendamentoSolicitado(dto(1L));

        verify(notificacaoService).aulaAgendadaPorSolicitacao(criado);
        verify(notificacaoService, never()).aulaAgendada(any());
        verify(pacoteService).debitar(any());
    }

    // ---------- aula com alerta de ausência do professor ----------

    private com.onePilates.agendamento.model.ConflitoAusencia alerta(Agendamento a) {
        com.onePilates.agendamento.model.ConflitoAusencia c =
                new com.onePilates.agendamento.model.ConflitoAusencia(a, null, futuro.minusHours(48), futuro.minusDays(5));
        c.setId(40L);
        return c;
    }

    @Test
    void excluir_aulaComAlertaNaoAvisaOProfessorAusenteEGuardaOMotivo() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        com.onePilates.agendamento.model.ConflitoAusencia c = alerta(a);
        when(agendamentoRepository.existsById(1L)).thenReturn(true);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(registroConflitos.pendente(1L)).thenReturn(Optional.of(c));

        service.excluirAgendamento(1L, "Cancelada automaticamente");

        assertTrue(emails().stream().noneMatch(e -> e.getTypeEmail() == TipoEmail.AULA_CANCELADA));
        verify(notificacaoService).aulaCancelada(eq(a), any(), eq(true));
        verify(registroConflitos).aulaExcluida(a, Optional.of(c), "Cancelada automaticamente");
    }

    @Test
    void atualizar_substitutoNumaAulaComAlertaNaoAvisaOAusenteEEncerraOAlerta() {
        Agendamento a = aula(1L, mariana, sala1, futuro, ana);
        com.onePilates.agendamento.model.ConflitoAusencia c = alerta(a);
        when(agendamentoRepository.findById(1L)).thenReturn(Optional.of(a));
        when(professorRepository.findById(6L)).thenReturn(Optional.of(joao));
        when(registroConflitos.pendente(1L)).thenReturn(Optional.of(c));
        salvarDevolvendoOMesmo();

        AgendamentoDTO mudanca = new AgendamentoDTO();
        mudanca.setProfessorId(6L);
        AgendamentoResponseDTO resp = service.atualizarAgendamento(1L, mudanca);

        List<EmailRequestDTO> enviados = emails();
        assertEquals(1, enviados.size());
        assertEquals(TipoEmail.AULA_CRIADA, enviados.get(0).getTypeEmail());
        verify(registroConflitos).aulaAtualizada(a, mariana, true, Optional.of(c));
        assertEquals(40L, resp.getConflitoAusencia().id());
    }
}
