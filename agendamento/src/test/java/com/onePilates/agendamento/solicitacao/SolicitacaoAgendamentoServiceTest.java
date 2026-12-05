package com.onePilates.agendamento.solicitacao;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.ausencia.conflito.ConflitoAusenciaRepository;
import com.onePilates.agendamento.ausencia.conflito.RegistroConflitos;
import com.onePilates.agendamento.ausencia.repository.AusenciaRepository;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.SolicitacaoAgendamento;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import com.onePilates.agendamento.pacote.dto.PacoteResponseDTO;
import com.onePilates.agendamento.pacote.service.PacoteAulaService;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.sala.repository.SalaRepository;
import com.onePilates.agendamento.solicitacao.dto.EspecialidadeSolicitavelDTO;
import com.onePilates.agendamento.solicitacao.dto.HorarioDisponivelDTO;
import com.onePilates.agendamento.solicitacao.dto.OpcoesConfirmacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.ProfessorOpcaoDTO;
import com.onePilates.agendamento.solicitacao.dto.ResultadoSolicitacaoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitacaoAgendamentoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitarAgendamentoDTO;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SolicitacaoAgendamentoServiceTest {

    // sábado, 05/12/2026 ao meio-dia em São Paulo; a próxima segunda é 07/12
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 5, 12, 0);
    private final LocalDate segunda = LocalDate.of(2026, 12, 7);
    private final LocalDateTime seg9 = segunda.atTime(9, 0);

    private SolicitacaoAgendamentoRepository solicitacoes;
    private AlunoRepository alunos;
    private EspecialidadeRepository especialidades;
    private ProfessorRepository professores;
    private SalaRepository salas;
    private AgendamentoRepository agendamentos;
    private AusenciaRepository ausencias;
    private ConflitoAusenciaRepository conflitos;
    private PacoteAulaService pacotes;
    private AgendamentoService agendamentoService;
    private NotificacaoService notificacoes;
    private RegistroConflitos registro;
    private SolicitacaoAgendamentoService service;

    private final Especialidade pilates = Fixtures.especialidade(1L, "Pilates");
    private final Especialidade rpg = Fixtures.especialidade(2L, "RPG");
    private final Aluno ana = Fixtures.aluno(53L, "Ana", "ana@teste.com");
    private final Aluno beto = Fixtures.aluno(54L, "Beto", "beto@teste.com");
    private final Professor camila = Fixtures.professor(5L, "Camila");
    private final Professor bruno = Fixtures.professor(6L, "Bruno");
    private final Professor inativo = Fixtures.professor(7L, "Zé");
    private final Sala grande = sala(3L, "Sala Grande", 5, 1);
    private final Sala pequena = sala(4L, "Sala Pequena", 1, 0);
    private final List<Agendamento> aulas = new ArrayList<>();

    private static Sala sala(long id, String nome, int capacidade, int pcd) {
        Sala s = Fixtures.sala(id, nome);
        s.setQuantidadeMaximaAlunos(capacidade);
        s.setQuantidadeEquipamentosPCD(pcd);
        return s;
    }

    @BeforeEach
    void setUp() {
        solicitacoes = mock(SolicitacaoAgendamentoRepository.class);
        alunos = mock(AlunoRepository.class);
        especialidades = mock(EspecialidadeRepository.class);
        professores = mock(ProfessorRepository.class);
        salas = mock(SalaRepository.class);
        agendamentos = mock(AgendamentoRepository.class);
        ausencias = mock(AusenciaRepository.class);
        conflitos = mock(ConflitoAusenciaRepository.class);
        pacotes = mock(PacoteAulaService.class);
        agendamentoService = mock(AgendamentoService.class);
        notificacoes = mock(NotificacaoService.class);
        registro = mock(RegistroConflitos.class);
        service = new SolicitacaoAgendamentoService(solicitacoes, alunos, especialidades, professores, salas, agendamentos,
                ausencias, conflitos, pacotes, agendamentoService, notificacoes, registro, clock);

        inativo.setStatus(false);
        when(alunos.findByEmail("ana@teste.com")).thenReturn(Optional.of(ana));
        when(alunos.findById(53L)).thenReturn(Optional.of(ana));
        when(especialidades.findById(1L)).thenReturn(Optional.of(pilates));
        when(especialidades.findById(2L)).thenReturn(Optional.of(rpg));
        when(pacotes.listar(53L)).thenReturn(List.of(new PacoteResponseDTO(1L, "Pilates", 2),
                new PacoteResponseDTO(2L, "RPG", 1), new PacoteResponseDTO(9L, "Yoga", 0)));
        when(professores.findByEspecialidadesId(1L)).thenReturn(List.of(camila, inativo, bruno));
        when(professores.findByEspecialidadesId(2L)).thenReturn(List.of(camila));
        when(salas.findByEspecialidadesId(1L)).thenReturn(List.of(pequena, grande));
        when(salas.findByEspecialidadesId(2L)).thenReturn(List.of(pequena));
        when(ausencias.findByProfessorId(anyLong())).thenReturn(List.of());
        when(agendamentos.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(aulas);
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of());
        when(solicitacoes.save(any(SolicitacaoAgendamento.class))).thenAnswer(inv -> inv.getArgument(0));
        when(registro.autorAtual()).thenReturn("Marina");
    }

    private Agendamento turma(long id, LocalDateTime quando, Professor professor, Sala sala, Aluno... dentro) {
        Agendamento a = Fixtures.aula(id, quando, pilates, professor, sala);
        for (Aluno aluno : dentro) {
            Fixtures.vincular(a, aluno);
        }
        aulas.add(a);
        return a;
    }

    private SolicitacaoAgendamento pedido(long id, Long especialidade, LocalDateTime quando, Professor preferido) {
        SolicitacaoAgendamento s = new SolicitacaoAgendamento(ana, especialidade == 1L ? pilates : rpg, preferido, quando,
                null, agora.minusHours(1));
        s.setId(id);
        return s;
    }

    private SolicitarAgendamentoDTO dto(LocalDateTime quando, Long professorId, Long agendamentoId) {
        return new SolicitarAgendamentoDTO(1L, quando, professorId, agendamentoId, null);
    }

    // ------------------------------------------------------------------ especialidades

    @Test
    void especialidadesSoComCreditoLivreDescontandoPedidosEComProfessoresAtivos() {
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of(pedido(1, 2L, seg9, null)));

        List<EspecialidadeSolicitavelDTO> lista = service.especialidades("ana@teste.com");

        assertThat(lista).extracting(EspecialidadeSolicitavelDTO::especialidade).containsExactly("Pilates");
        assertThat(lista.get(0).creditosDisponiveis()).isEqualTo(2);
        assertThat(lista.get(0).professores()).extracting(ProfessorOpcaoDTO::nome).containsExactly("Bruno", "Camila");
    }

    @Test
    void alunoDesconhecidoNaoEncontrado() {
        assertThatThrownBy(() -> service.especialidades("x@teste.com")).isInstanceOf(EntidadeNaoEncontradaException.class);
        assertThatThrownBy(() -> service.horarios("ana@teste.com", 99L, null, null, null))
                .isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    // ------------------------------------------------------------------ horários

    @Test
    void horariosMostramTurmaComVagaEHorariosLivresSoEmDiaUtilEFuturo() {
        turma(10, seg9, camila, grande, beto);
        // Ana já tem aula às 10h e um pedido às 11h: esses horários somem
        Agendamento outra = Fixtures.aula(11L, segunda.atTime(10, 0), rpg, bruno, pequena);
        Fixtures.vincular(outra, ana);
        aulas.add(outra);
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of(pedido(1, 2L, segunda.atTime(11, 0), null)));
        // Bruno ausente das 15h às 16h59
        Ausencia ausencia = new Ausencia();
        ausencia.setProfessor(bruno);
        ausencia.setDataInicio(segunda.atTime(15, 0));
        ausencia.setDataFim(segunda.atTime(16, 59));
        when(ausencias.findByProfessorId(6L)).thenReturn(List.of(ausencia));

        List<HorarioDisponivelDTO> h = service.horarios("ana@teste.com", 1L, agora.toLocalDate().minusDays(3), segunda, null);

        assertThat(h).allMatch(x -> x.dataHora().toLocalDate().equals(segunda));
        assertThat(h).extracting(HorarioDisponivelDTO::dataHora)
                .doesNotContain(segunda.atTime(10, 0), segunda.atTime(11, 0));
        HorarioDisponivelDTO turma = h.stream().filter(x -> x.tipo().equals(HorarioDisponivelDTO.TURMA)).findFirst().orElseThrow();
        assertThat(turma.agendamentoId()).isEqualTo(10L);
        assertThat(turma.vagas()).isEqualTo(4);
        assertThat(turma.professor()).isEqualTo("Camila");
        assertThat(turma.sala()).isEqualTo("Sala Grande");
        HorarioDisponivelDTO livre9 = h.stream()
                .filter(x -> x.dataHora().equals(seg9) && x.tipo().equals(HorarioDisponivelDTO.SOLICITAR)).findFirst().orElseThrow();
        assertThat(livre9.professores()).extracting(ProfessorOpcaoDTO::nome).containsExactly("Bruno");
        HorarioDisponivelDTO livre15 = h.stream().filter(x -> x.dataHora().equals(segunda.atTime(15, 0))).findFirst().orElseThrow();
        assertThat(livre15.professores()).extracting(ProfessorOpcaoDTO::nome).containsExactly("Camila");
        assertThat(h).hasSize(11);
    }

    @Test
    void turmasCheiaIndividualComAlertaOuDeOutroProfessorNaoAparecem() {
        Sala cheia = sala(8L, "Cheia", 1, 0);
        turma(10, seg9, camila, cheia);                 // individual
        Sala dupla = sala(9L, "Dupla", 2, 0);
        turma(11, seg9, bruno, dupla, beto, Fixtures.aluno(55L, "Caio", "c@t.com")); // cheia
        turma(12, segunda.atTime(10, 0), camila, grande);  // com alerta de ausência
        turma(13, segunda.atTime(11, 0), bruno, grande);    // outro professor
        Agendamento outraEspecialidade = Fixtures.aula(14L, segunda.atTime(12, 0), rpg, camila, grande);
        aulas.add(outraEspecialidade);
        Agendamento semProfessorAtivo = turma(15, segunda.atTime(13, 0), inativo, grande);
        ConflitoAusencia alerta = new ConflitoAusencia(aulas.get(2), null, agora, agora);
        when(conflitos.findByAgendamentoIdInAndStatus(anyCollection(), eq(StatusConflitoAusencia.PENDENTE)))
                .thenReturn(List.of(alerta));

        List<HorarioDisponivelDTO> h = service.horarios("ana@teste.com", 1L, segunda, segunda, 5L);

        assertThat(h).noneMatch(x -> x.tipo().equals(HorarioDisponivelDTO.TURMA));
        assertThat(semProfessorAtivo.getProfessor().getStatus()).isFalse();
        // com filtro de professor, só Camila aparece nos horários livres; às 9h e 10h ela já está dando aula
        assertThat(h).allMatch(x -> x.professores().stream().allMatch(p -> p.id().equals(5L)));
        assertThat(h).extracting(HorarioDisponivelDTO::dataHora).doesNotContain(seg9, segunda.atTime(10, 0));
    }

    @Test
    void alunoComLimitacaoSoVeTurmaESalaComEquipamentoLivre() {
        ana.setAlunoComLimitacoesFisicas(true);
        Aluno outroPcd = Fixtures.aluno(56L, "Dani", "d@t.com");
        outroPcd.setAlunoComLimitacoesFisicas(true);
        turma(10, seg9, camila, grande, outroPcd);       // único equipamento já em uso
        turma(11, segunda.atTime(10, 0), camila, grande, beto);
        when(salas.findByEspecialidadesId(1L)).thenReturn(List.of(pequena, grande));

        List<HorarioDisponivelDTO> h = service.horarios("ana@teste.com", 1L, segunda, segunda, null);

        assertThat(h).filteredOn(x -> x.tipo().equals(HorarioDisponivelDTO.TURMA))
                .extracting(HorarioDisponivelDTO::agendamentoId).containsExactly(11L);
        // às 9h a Sala Grande está ocupada e a pequena não tem equipamento adaptado
        assertThat(h).filteredOn(x -> x.dataHora().equals(seg9)).isEmpty();
    }

    @Test
    void intervaloInvertidoOuAlemDoLimite() {
        assertThat(service.horarios("ana@teste.com", 1L, segunda, segunda.minusDays(1), null)).isEmpty();
        service.diasAFrente = 2;
        List<HorarioDisponivelDTO> h = service.horarios("ana@teste.com", 1L, null, segunda.plusDays(10), null);
        assertThat(h).isNotEmpty().allMatch(x -> x.dataHora().toLocalDate().equals(segunda));
    }

    @Test
    void semCreditoNaoVeHorarios() {
        when(pacotes.listar(53L)).thenReturn(List.of(new PacoteResponseDTO(1L, "Pilates", 0)));
        assertThatThrownBy(() -> service.horarios("ana@teste.com", 1L, null, null, null))
                .isInstanceOf(OperacaoInvalidaException.class).hasMessageContaining("créditos livres de Pilates");
    }

    // ------------------------------------------------------------------ solicitar

    @Test
    void pedidoComProfessorPreferidoReservaCreditoEAvisaAGestao() {
        ResultadoSolicitacaoDTO r = service.solicitar("ana@teste.com",
                new SolicitarAgendamentoDTO(1L, seg9.plusMinutes(30), 6L, null, "  joelho  "));

        assertThat(r.tipo()).isEqualTo(ResultadoSolicitacaoDTO.SOLICITADA);
        assertThat(r.solicitacao().dataHora()).isEqualTo(seg9);
        assertThat(r.solicitacao().professor()).isEqualTo("Bruno");
        assertThat(r.solicitacao().observacao()).isEqualTo("joelho");
        assertThat(r.solicitacao().status()).isEqualTo(StatusSolicitacaoAgendamento.PENDENTE);
        verify(notificacoes).solicitacaoRecebida(any(SolicitacaoAgendamento.class));
    }

    @Test
    void pedidoSemPreferencia() {
        ResultadoSolicitacaoDTO r = service.solicitar("ana@teste.com", dto(seg9, null, null));
        assertThat(r.solicitacao().professorId()).isNull();
        assertThat(r.solicitacao().observacao()).isNull();
    }

    @Test
    void turmaComVagaEntraDireto() {
        turma(10, seg9, camila, grande, beto);
        ResultadoSolicitacaoDTO r = service.solicitar("ana@teste.com", dto(seg9, null, 10L));

        assertThat(r.tipo()).isEqualTo(ResultadoSolicitacaoDTO.AGENDADA);
        assertThat(r.agendamentoId()).isEqualTo(10L);
        assertThat(r.mensagem()).contains("Camila");
        ArgumentCaptor<AgendamentoDTO> captor = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(agendamentoService).atualizarAgendamento(eq(10L), captor.capture());
        assertThat(captor.getValue().getAlunoIds()).containsExactlyInAnyOrder(53L, 54L);
        verifyNoInteractions(notificacoes);
    }

    @Test
    void turmaQueNaoExisteMaisOuEncheu() {
        turma(10, seg9, camila, pequena, beto);
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg9, null, 10L)))
                .isInstanceOf(OperacaoInvalidaException.class).hasMessageContaining("não tem mais vaga");
    }

    @Test
    void regrasDoHorarioDoPedido() {
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(LocalDateTime.of(2026, 12, 12, 9, 0), null, null)))
                .hasMessageContaining("segunda a sexta");
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(segunda.atTime(20, 0), null, null)))
                .hasMessageContaining("08:00 e 20:00");
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(segunda.atTime(7, 0), null, null)))
                .hasMessageContaining("08:00 e 20:00");
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(LocalDateTime.of(2026, 12, 4, 9, 0), null, null)))
                .hasMessageContaining("antecedência");
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(LocalDateTime.of(2027, 2, 1, 9, 0), null, null)))
                .hasMessageContaining("30 dias");
        verifyNoInteractions(notificacoes);
    }

    @Test
    void alunoInativoOuSemCreditoNaoPede() {
        when(pacotes.listar(53L)).thenReturn(List.of(new PacoteResponseDTO(1L, "Pilates", 1)));
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of(pedido(1, 1L, segunda.atTime(15, 0), null)));
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg9, null, null)))
                .hasMessageContaining("créditos livres");
        ana.setStatus(false);
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg9, null, null)))
                .hasMessageContaining("inativo");
    }

    @Test
    void horarioOcupadoProfessorOuSalaIndisponivel() {
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of(pedido(1, 2L, seg9, null)));
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg9, null, null)))
                .hasMessageContaining("já tem uma aula ou um pedido");

        LocalDateTime seg10 = segunda.atTime(10, 0);
        turma(10, seg10, camila, pequena, beto);
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg10, 5L, null)))
                .hasMessageContaining("Esse professor não está disponível");
        turma(11, seg10, bruno, grande, Fixtures.aluno(57L, "Eva", "e@t.com"));
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(seg10, null, null)))
                .hasMessageContaining("Nenhum professor");

        when(salas.findByEspecialidadesId(1L)).thenReturn(List.of());
        assertThatThrownBy(() -> service.solicitar("ana@teste.com", dto(segunda.atTime(14, 0), null, null)))
                .hasMessageContaining("sala livre");
    }

    // ------------------------------------------------------------------ pedidos do aluno

    @Test
    void minhasECancelarPendente() {
        SolicitacaoAgendamento s = pedido(1, 1L, seg9, camila);
        when(solicitacoes.findTop30ByAlunoIdOrderByCriadoEmDesc(53L)).thenReturn(List.of(s));
        when(solicitacoes.findByIdAndAlunoId(1L, 53L)).thenReturn(Optional.of(s));

        assertThat(service.minhas("ana@teste.com")).extracting(SolicitacaoAgendamentoDTO::professor).containsExactly("Camila");
        SolicitacaoAgendamentoDTO cancelada = service.cancelarMinha("ana@teste.com", 1L);
        assertThat(cancelada.status()).isEqualTo(StatusSolicitacaoAgendamento.CANCELADA);
        assertThat(cancelada.respondidoPor()).isEqualTo("Ana");
        assertThatThrownBy(() -> service.cancelarMinha("ana@teste.com", 1L)).hasMessageContaining("já foi respondida");
        assertThatThrownBy(() -> service.cancelarMinha("ana@teste.com", 2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    // ------------------------------------------------------------------ gestão

    @Test
    void pendentesEOpcoesComOProfessorPedidoPrimeiro() {
        SolicitacaoAgendamento s = pedido(1, 1L, seg9, camila);
        when(solicitacoes.findByStatusAndDataHoraAfterOrderByDataHoraAsc(StatusSolicitacaoAgendamento.PENDENTE, agora))
                .thenReturn(List.of(s));
        when(solicitacoes.findById(1L)).thenReturn(Optional.of(s));
        // o próprio pedido não conta como horário ocupado da aluna
        when(solicitacoes.findByAlunoIdAndStatusAndDataHoraAfter(eq(53L), eq(StatusSolicitacaoAgendamento.PENDENTE), any()))
                .thenReturn(List.of(s));

        assertThat(service.pendentes()).hasSize(1);
        OpcoesConfirmacaoDTO opcoes = service.opcoes(1L);
        assertThat(opcoes.professores()).extracting(ProfessorOpcaoDTO::nome).containsExactly("Camila", "Bruno");
        assertThat(opcoes.salas()).extracting(s2 -> s2.nome()).containsExactly("Sala Grande", "Sala Pequena");
        assertThatThrownBy(() -> service.opcoes(2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void confirmarComASugestaoCriaAAula() {
        SolicitacaoAgendamento s = pedido(1, 1L, seg9, camila);
        when(solicitacoes.findById(1L)).thenReturn(Optional.of(s));
        Agendamento criada = Fixtures.aula(99L, seg9, pilates, camila, grande);
        when(agendamentoService.criarAgendamentoSolicitado(any())).thenReturn(criada);

        SolicitacaoAgendamentoDTO r = service.confirmar(1L, null, null);

        ArgumentCaptor<AgendamentoDTO> captor = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(agendamentoService).criarAgendamentoSolicitado(captor.capture());
        assertThat(captor.getValue().getProfessorId()).isEqualTo(5L);
        assertThat(captor.getValue().getSalaId()).isEqualTo(3L);
        assertThat(captor.getValue().getEspecialidadeId()).isEqualTo(1L);
        assertThat(captor.getValue().getDataHora()).isEqualTo(seg9);
        assertThat(captor.getValue().getAlunoIds()).containsExactly(53L);
        assertThat(r.status()).isEqualTo(StatusSolicitacaoAgendamento.CONFIRMADA);
        assertThat(r.agendamentoId()).isEqualTo(99L);
        assertThat(r.respondidoPor()).isEqualTo("Marina");
        assertThatThrownBy(() -> service.confirmar(1L, null, null)).hasMessageContaining("já foi respondida");
    }

    @Test
    void confirmarComEscolhaDaSecretaria() {
        SolicitacaoAgendamento s = pedido(1, 1L, seg9, null);
        when(solicitacoes.findById(1L)).thenReturn(Optional.of(s));
        when(agendamentoService.criarAgendamentoSolicitado(any())).thenReturn(Fixtures.aula(99L, seg9, pilates, bruno, pequena));

        service.confirmar(1L, 6L, 4L);

        ArgumentCaptor<AgendamentoDTO> captor = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(agendamentoService).criarAgendamentoSolicitado(captor.capture());
        assertThat(captor.getValue().getProfessorId()).isEqualTo(6L);
        assertThat(captor.getValue().getSalaId()).isEqualTo(4L);
    }

    @Test
    void confirmarSemProfessorOuSalaLivre() {
        SolicitacaoAgendamento s = pedido(1, 2L, seg9, null);
        when(solicitacoes.findById(1L)).thenReturn(Optional.of(s));
        Agendamento ocupada = Fixtures.aula(20L, seg9, pilates, camila, grande);
        aulas.add(ocupada);
        assertThatThrownBy(() -> service.confirmar(1L, null, null)).hasMessageContaining("Nenhum professor");

        aulas.clear();
        aulas.add(Fixtures.aula(21L, seg9, pilates, bruno, pequena));
        assertThatThrownBy(() -> service.confirmar(1L, null, null)).hasMessageContaining("Nenhuma sala");
        verifyNoInteractions(agendamentoService);
    }

    @Test
    void recusarAvisaOAluno() {
        SolicitacaoAgendamento s = pedido(1, 1L, seg9, null);
        when(solicitacoes.findById(1L)).thenReturn(Optional.of(s));

        SolicitacaoAgendamentoDTO r = service.recusar(1L, "Sem professor nesse dia");

        assertThat(r.status()).isEqualTo(StatusSolicitacaoAgendamento.RECUSADA);
        assertThat(r.resposta()).isEqualTo("Sem professor nesse dia");
        verify(notificacoes).solicitacaoRecusada(s);
    }

    @Test
    void expirarVencidasAvisaCadaAluno() {
        SolicitacaoAgendamento a = pedido(1, 1L, agora.minusHours(1), null);
        SolicitacaoAgendamento b = pedido(2, 1L, agora, null);
        when(solicitacoes.findByStatusAndDataHoraLessThanEqual(StatusSolicitacaoAgendamento.PENDENTE, agora))
                .thenReturn(List.of(a, b));

        assertThat(service.expirarVencidas()).isEqualTo(2);

        assertThat(a.getStatus()).isEqualTo(StatusSolicitacaoAgendamento.EXPIRADA);
        assertThat(b.getRespondidoPor()).isEqualTo(RegistroConflitos.SISTEMA);
        verify(notificacoes).solicitacaoExpirada(a);
        verify(notificacoes).solicitacaoExpirada(b);
    }

    @Test
    void observacaoLongaECortadaEVaziaViraNula() {
        SolicitacaoAgendamento s = new SolicitacaoAgendamento(ana, pilates, null, seg9, "x".repeat(400), agora);
        assertThat(s.getObservacao()).hasSize(300);
        s.encerrar(StatusSolicitacaoAgendamento.RECUSADA, "Marina", "   ", agora);
        assertThat(s.getResposta()).isNull();
        assertThat(s.getRespondidoEm()).isEqualTo(agora);
        assertThat(s.isPendente()).isFalse();
    }
}
