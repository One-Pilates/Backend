package com.onePilates.agendamento.solicitacao;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.ausencia.conflito.ConflitoAusenciaRepository;
import com.onePilates.agendamento.ausencia.conflito.RegistroConflitos;
import com.onePilates.agendamento.ausencia.repository.AusenciaRepository;
import com.onePilates.agendamento.ausencia.service.AusenciaRegra;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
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
import com.onePilates.agendamento.solicitacao.dto.SalaOpcaoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitacaoAgendamentoDTO;
import com.onePilates.agendamento.solicitacao.dto.SolicitarAgendamentoDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Aluno pedindo aula pelo app.
 * <ol>
 *   <li>Ele escolhe uma especialidade em que tem crédito livre (saldo menos pedidos que esperam resposta).</li>
 *   <li>A agenda mostra, de segunda a sexta das 8h às 20h, as turmas coletivas com vaga e os horários livres
 *       (com professor que atende a especialidade, sem ausência, e sala compatível).</li>
 *   <li>Turma com vaga: o aluno entra direto e o crédito é descontado como em qualquer aula.</li>
 *   <li>Qualquer outro caso vira um pedido: o crédito fica reservado e a secretaria confirma (a aula é criada) ou
 *       recusa (o crédito fica livre de novo). O aluno é avisado nos dois casos, e também se o horário chegar sem
 *       resposta.</li>
 * </ol>
 * As demais regras continuam valendo porque a aula é criada pelo {@link AgendamentoService}.
 */
@Service
public class SolicitacaoAgendamentoService {

    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    static final int ABERTURA = 8;
    static final int FECHAMENTO = 20;

    private final SolicitacaoAgendamentoRepository solicitacaoRepository;
    private final AlunoRepository alunoRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final ProfessorRepository professorRepository;
    private final SalaRepository salaRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final AusenciaRepository ausenciaRepository;
    private final ConflitoAusenciaRepository conflitoRepository;
    private final PacoteAulaService pacoteService;
    private final AgendamentoService agendamentoService;
    private final NotificacaoService notificacaoService;
    private final RegistroConflitos registro;
    private final Clock clock;

    /** O aluno não pede aula para daqui a pouco: a secretaria precisa de tempo para responder. */
    @Value("${app.solicitacao.antecedencia-minima-horas:2}")
    long antecedenciaMinimaHoras = 2;
    /** Até quantos dias à frente a agenda do aluno mostra horários. */
    @Value("${app.solicitacao.dias-a-frente:30}")
    long diasAFrente = 30;

    @Autowired
    public SolicitacaoAgendamentoService(SolicitacaoAgendamentoRepository solicitacaoRepository, AlunoRepository alunoRepository,
                                         EspecialidadeRepository especialidadeRepository, ProfessorRepository professorRepository,
                                         SalaRepository salaRepository, AgendamentoRepository agendamentoRepository,
                                         AusenciaRepository ausenciaRepository, ConflitoAusenciaRepository conflitoRepository,
                                         PacoteAulaService pacoteService, AgendamentoService agendamentoService,
                                         NotificacaoService notificacaoService, RegistroConflitos registro) {
        this(solicitacaoRepository, alunoRepository, especialidadeRepository, professorRepository, salaRepository,
                agendamentoRepository, ausenciaRepository, conflitoRepository, pacoteService, agendamentoService,
                notificacaoService, registro, Clock.systemDefaultZone());
    }

    SolicitacaoAgendamentoService(SolicitacaoAgendamentoRepository solicitacaoRepository, AlunoRepository alunoRepository,
                                  EspecialidadeRepository especialidadeRepository, ProfessorRepository professorRepository,
                                  SalaRepository salaRepository, AgendamentoRepository agendamentoRepository,
                                  AusenciaRepository ausenciaRepository, ConflitoAusenciaRepository conflitoRepository,
                                  PacoteAulaService pacoteService, AgendamentoService agendamentoService,
                                  NotificacaoService notificacaoService, RegistroConflitos registro, Clock clock) {
        this.solicitacaoRepository = solicitacaoRepository;
        this.alunoRepository = alunoRepository;
        this.especialidadeRepository = especialidadeRepository;
        this.professorRepository = professorRepository;
        this.salaRepository = salaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.ausenciaRepository = ausenciaRepository;
        this.conflitoRepository = conflitoRepository;
        this.pacoteService = pacoteService;
        this.agendamentoService = agendamentoService;
        this.notificacaoService = notificacaoService;
        this.registro = registro;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ aluno

    /** Especialidades em que o aluno tem crédito livre, cada uma com os professores ativos que a atendem. */
    @Transactional(readOnly = true)
    public List<EspecialidadeSolicitavelDTO> especialidades(String email) {
        Aluno aluno = alunoDoToken(email);
        Map<Long, Integer> creditos = creditosLivres(aluno);
        List<EspecialidadeSolicitavelDTO> resultado = new ArrayList<>();
        for (PacoteResponseDTO p : pacoteService.listar(aluno.getId())) {
            int livres = creditos.getOrDefault(p.especialidadeId(), 0);
            if (livres <= 0) {
                continue;
            }
            List<ProfessorOpcaoDTO> professores = professoresAtivos(p.especialidadeId()).stream()
                    .map(SolicitacaoAgendamentoService::opcao).toList();
            resultado.add(new EspecialidadeSolicitavelDTO(p.especialidadeId(), p.especialidade(), livres, professores));
        }
        return resultado;
    }

    /** Horários que o aluno pode pegar na especialidade, do mais cedo ao mais tarde. */
    @Transactional(readOnly = true)
    public List<HorarioDisponivelDTO> horarios(String email, Long especialidadeId, LocalDate de, LocalDate ate, Long professorId) {
        Aluno aluno = alunoDoToken(email);
        Especialidade especialidade = especialidade(especialidadeId);
        exigirCredito(aluno, especialidade);
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate hoje = agora.toLocalDate();
        LocalDate inicio = de == null || de.isBefore(hoje) ? hoje : de;
        LocalDate limite = hoje.plusDays(diasAFrente);
        LocalDate fim = ate == null || ate.isAfter(limite) ? limite : ate;
        if (fim.isBefore(inicio)) {
            return List.of();
        }

        Grade grade = new Grade(aluno, especialidade, inicio.atStartOfDay(), fim.plusDays(1).atStartOfDay(), agora);
        List<HorarioDisponivelDTO> horarios = new ArrayList<>();
        LocalDateTime primeiroHorario = agora.plusHours(antecedenciaMinimaHoras);
        for (LocalDate dia = inicio; !dia.isAfter(fim); dia = dia.plusDays(1)) {
            if (dia.getDayOfWeek() == DayOfWeek.SATURDAY || dia.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            for (int hora = ABERTURA; hora < FECHAMENTO; hora++) {
                LocalDateTime dataHora = dia.atTime(hora, 0);
                if (dataHora.isBefore(primeiroHorario) || !grade.alunoPodeNoHorario(dataHora)) {
                    continue;
                }
                for (Agendamento turma : grade.turmasComVaga(dataHora, professorId)) {
                    horarios.add(new HorarioDisponivelDTO(dataHora, HorarioDisponivelDTO.TURMA, turma.getId(),
                            turma.getProfessor().getId(), turma.getProfessor().getNome(), turma.getSala().getNome(),
                            vagas(turma), List.of()));
                }
                List<Professor> livres = grade.professoresLivres(dataHora, professorId);
                if (!livres.isEmpty() && !grade.salasLivres(dataHora).isEmpty()) {
                    horarios.add(new HorarioDisponivelDTO(dataHora, HorarioDisponivelDTO.SOLICITAR, null, null, null,
                            null, null, livres.stream().map(SolicitacaoAgendamentoService::opcao).toList()));
                }
            }
        }
        return horarios;
    }

    /** Entra direto na turma com vaga ou registra o pedido para a secretaria. */
    @Transactional
    public ResultadoSolicitacaoDTO solicitar(String email, SolicitarAgendamentoDTO dto) {
        Aluno aluno = alunoDoToken(email);
        if (Boolean.FALSE.equals(aluno.getStatus())) {
            throw new OperacaoInvalidaException("Seu cadastro está inativo. Fale com a secretaria.");
        }
        Especialidade especialidade = especialidade(dto.especialidadeId());
        exigirCredito(aluno, especialidade);
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime dataHora = dto.dataHora().withMinute(0).withSecond(0).withNano(0);
        validarHorario(dataHora, agora);

        Grade grade = new Grade(aluno, especialidade, dataHora, dataHora.plusHours(1), agora);
        if (!grade.alunoPodeNoHorario(dataHora)) {
            throw new OperacaoInvalidaException("Você já tem uma aula ou um pedido nesse horário.");
        }
        if (dto.agendamentoId() != null) {
            return entrarNaTurma(aluno, dto.agendamentoId(), dataHora, grade);
        }

        Professor preferido = null;
        if (dto.professorId() != null) {
            preferido = grade.professoresLivres(dataHora, dto.professorId()).stream().findFirst()
                    .orElseThrow(() -> new OperacaoInvalidaException(
                            "Esse professor não está disponível no horário escolhido. Escolha outro horário ou outro professor."));
        } else if (grade.professoresLivres(dataHora, null).isEmpty()) {
            throw new OperacaoInvalidaException("Nenhum professor está disponível nesse horário. Escolha outro.");
        }
        if (grade.salasLivres(dataHora).isEmpty()) {
            throw new OperacaoInvalidaException("Não há sala livre para essa especialidade no horário. Escolha outro.");
        }

        SolicitacaoAgendamento s = solicitacaoRepository.save(
                new SolicitacaoAgendamento(aluno, especialidade, preferido, dataHora, dto.observacao(), agora));
        notificacaoService.solicitacaoRecebida(s);
        return new ResultadoSolicitacaoDTO(ResultadoSolicitacaoDTO.SOLICITADA,
                "Pedido enviado. A secretaria vai confirmar e você será avisado. O crédito fica reservado até a resposta.",
                null, SolicitacaoAgendamentoDTO.de(s));
    }

    private ResultadoSolicitacaoDTO entrarNaTurma(Aluno aluno, Long agendamentoId, LocalDateTime dataHora, Grade grade) {
        Agendamento turma = grade.turmasComVaga(dataHora, null).stream()
                .filter(a -> a.getId().equals(agendamentoId))
                .findFirst()
                .orElseThrow(() -> new OperacaoInvalidaException(
                        "Essa turma não tem mais vaga ou não está disponível. Atualize os horários e tente de novo."));
        Set<Long> alunos = turma.getAgendamentoAlunos().stream().map(v -> v.getAluno().getId())
                .collect(Collectors.toCollection(HashSet::new));
        alunos.add(aluno.getId());
        AgendamentoDTO atualizacao = new AgendamentoDTO();
        atualizacao.setAlunoIds(alunos);
        agendamentoService.atualizarAgendamento(turma.getId(), atualizacao);
        return new ResultadoSolicitacaoDTO(ResultadoSolicitacaoDTO.AGENDADA,
                "Pronto! Você está na turma de " + dataHora.format(DATA_HORA) + " com " + turma.getProfessor().getNome() + ".",
                turma.getId(), null);
    }

    /** Pedidos do aluno, os mais recentes primeiro. */
    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoDTO> minhas(String email) {
        Aluno aluno = alunoDoToken(email);
        return solicitacaoRepository.findTop30ByAlunoIdOrderByCriadoEmDesc(aluno.getId()).stream()
                .map(SolicitacaoAgendamentoDTO::de).toList();
    }

    /** O aluno desiste de um pedido que ainda não foi respondido; o crédito reservado fica livre. */
    @Transactional
    public SolicitacaoAgendamentoDTO cancelarMinha(String email, Long id) {
        Aluno aluno = alunoDoToken(email);
        SolicitacaoAgendamento s = solicitacaoRepository.findByIdAndAlunoId(id, aluno.getId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Solicitação não encontrada"));
        exigirPendente(s);
        s.encerrar(StatusSolicitacaoAgendamento.CANCELADA, aluno.getNome(), "Cancelada pelo aluno", LocalDateTime.now(clock));
        return SolicitacaoAgendamentoDTO.de(solicitacaoRepository.save(s));
    }

    // ------------------------------------------------------------------ secretaria e administração

    /** Pedidos esperando resposta, do horário mais próximo ao mais distante. */
    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoDTO> pendentes() {
        return solicitacaoRepository.findByStatusAndDataHoraAfterOrderByDataHoraAsc(
                        StatusSolicitacaoAgendamento.PENDENTE, LocalDateTime.now(clock)).stream()
                .map(SolicitacaoAgendamentoDTO::de).toList();
    }

    /** Professores e salas livres no horário do pedido; a sugestão vem primeiro. */
    @Transactional(readOnly = true)
    public OpcoesConfirmacaoDTO opcoes(Long id) {
        SolicitacaoAgendamento s = buscar(id);
        Grade grade = gradeDo(s);
        List<Professor> professores = new ArrayList<>(grade.professoresLivres(s.getDataHora(), null));
        professores.sort(Comparator.comparing((Professor p) -> !p.getId().equals(s.getProfessorId()))
                .thenComparing(Professor::getNome, Comparator.nullsLast(String::compareToIgnoreCase)));
        return new OpcoesConfirmacaoDTO(
                professores.stream().map(SolicitacaoAgendamentoService::opcao).toList(),
                grade.salasLivres(s.getDataHora()).stream()
                        .map(sala -> new SalaOpcaoDTO(sala.getId(), sala.getNome(), sala.getQuantidadeMaximaAlunos()))
                        .toList());
    }

    /** Cria a aula com o professor e a sala escolhidos (ou a sugestão) e avisa o aluno. */
    @Transactional
    public SolicitacaoAgendamentoDTO confirmar(Long id, Long professorId, Long salaId) {
        SolicitacaoAgendamento s = buscar(id);
        exigirPendente(s);
        OpcoesConfirmacaoDTO opcoes = opcoes(id);
        Long professor = professorId != null ? professorId
                : opcoes.professores().stream().findFirst().map(ProfessorOpcaoDTO::id).orElseThrow(() ->
                new OperacaoInvalidaException("Nenhum professor está livre nesse horário. Recuse o pedido ou libere a agenda."));
        Long sala = salaId != null ? salaId
                : opcoes.salas().stream().findFirst().map(SalaOpcaoDTO::id).orElseThrow(() ->
                new OperacaoInvalidaException("Nenhuma sala está livre nesse horário. Recuse o pedido ou libere a agenda."));

        AgendamentoDTO aula = new AgendamentoDTO();
        aula.setDataHora(s.getDataHora());
        aula.setProfessorId(professor);
        aula.setSalaId(sala);
        aula.setEspecialidadeId(s.getEspecialidadeId());
        aula.setAlunoIds(new HashSet<>(Set.of(s.getAlunoId())));
        Agendamento criada = agendamentoService.criarAgendamentoSolicitado(aula);

        s.setAgendamentoId(criada.getId());
        s.encerrar(StatusSolicitacaoAgendamento.CONFIRMADA, registro.autorAtual(), null, LocalDateTime.now(clock));
        return SolicitacaoAgendamentoDTO.de(solicitacaoRepository.save(s));
    }

    @Transactional
    public SolicitacaoAgendamentoDTO recusar(Long id, String motivo) {
        SolicitacaoAgendamento s = buscar(id);
        exigirPendente(s);
        s.encerrar(StatusSolicitacaoAgendamento.RECUSADA, registro.autorAtual(), motivo, LocalDateTime.now(clock));
        solicitacaoRepository.save(s);
        notificacaoService.solicitacaoRecusada(s);
        return SolicitacaoAgendamentoDTO.de(s);
    }

    /** Rotina: pedido cujo horário chegou sem resposta vira EXPIRADA e o aluno é avisado. */
    @Transactional
    public int expirarVencidas() {
        LocalDateTime agora = LocalDateTime.now(clock);
        List<SolicitacaoAgendamento> vencidas = solicitacaoRepository
                .findByStatusAndDataHoraLessThanEqual(StatusSolicitacaoAgendamento.PENDENTE, agora);
        for (SolicitacaoAgendamento s : vencidas) {
            s.encerrar(StatusSolicitacaoAgendamento.EXPIRADA, RegistroConflitos.SISTEMA,
                    "O horário chegou sem resposta da secretaria", agora);
            solicitacaoRepository.save(s);
            notificacaoService.solicitacaoExpirada(s);
        }
        return vencidas.size();
    }

    // ------------------------------------------------------------------ regras

    /** Saldo do pacote menos os pedidos que ainda esperam resposta, por especialidade. */
    Map<Long, Integer> creditosLivres(Aluno aluno) {
        Map<Long, Integer> livres = new HashMap<>();
        for (PacoteResponseDTO p : pacoteService.listar(aluno.getId())) {
            livres.put(p.especialidadeId(), p.saldo());
        }
        for (SolicitacaoAgendamento s : solicitacaoRepository.findByAlunoIdAndStatusAndDataHoraAfter(
                aluno.getId(), StatusSolicitacaoAgendamento.PENDENTE, LocalDateTime.now(clock))) {
            livres.merge(s.getEspecialidadeId(), -1, Integer::sum);
        }
        return livres;
    }

    private void exigirCredito(Aluno aluno, Especialidade especialidade) {
        if (creditosLivres(aluno).getOrDefault(especialidade.getId(), 0) <= 0) {
            throw new OperacaoInvalidaException("Você não tem créditos livres de " + especialidade.getNome()
                    + ". Fale com a secretaria para renovar o pacote.");
        }
    }

    void validarHorario(LocalDateTime dataHora, LocalDateTime agora) {
        DayOfWeek dia = dataHora.getDayOfWeek();
        if (dia == DayOfWeek.SATURDAY || dia == DayOfWeek.SUNDAY) {
            throw new OperacaoInvalidaException("O estúdio funciona de segunda a sexta.");
        }
        if (dataHora.getHour() < ABERTURA || dataHora.getHour() >= FECHAMENTO) {
            throw new OperacaoInvalidaException("As aulas acontecem entre 08:00 e 20:00.");
        }
        if (dataHora.isBefore(agora.plusHours(antecedenciaMinimaHoras))) {
            throw new OperacaoInvalidaException("Escolha um horário com pelo menos " + antecedenciaMinimaHoras
                    + "h de antecedência.");
        }
        if (ChronoUnit.DAYS.between(agora.toLocalDate(), dataHora.toLocalDate()) > diasAFrente) {
            throw new OperacaoInvalidaException("Dá para pedir aulas até " + diasAFrente + " dias à frente.");
        }
    }

    private void exigirPendente(SolicitacaoAgendamento s) {
        if (!s.isPendente()) {
            throw new OperacaoInvalidaException("Essa solicitação já foi respondida.");
        }
    }

    private Grade gradeDo(SolicitacaoAgendamento s) {
        Aluno aluno = alunoRepository.findById(s.getAlunoId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"));
        return new Grade(aluno, especialidade(s.getEspecialidadeId()), s.getDataHora(), s.getDataHora().plusHours(1),
                LocalDateTime.now(clock), s.getId());
    }

    private SolicitacaoAgendamento buscar(Long id) {
        return solicitacaoRepository.findById(id)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Solicitação não encontrada"));
    }

    private Especialidade especialidade(Long id) {
        return especialidadeRepository.findById(id)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Especialidade não encontrada"));
    }

    private Aluno alunoDoToken(String email) {
        return alunoRepository.findByEmail(email)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"));
    }

    private List<Professor> professoresAtivos(Long especialidadeId) {
        return professorRepository.findByEspecialidadesId(especialidadeId).stream()
                .filter(p -> !Boolean.FALSE.equals(p.getStatus()))
                .sorted(Comparator.comparing(Professor::getNome, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    private static ProfessorOpcaoDTO opcao(Professor p) {
        return new ProfessorOpcaoDTO(p.getId(), p.getNome(), p.getFoto());
    }

    private static int vagas(Agendamento aula) {
        return aula.getSala().getQuantidadeMaximaAlunos() - aula.getAgendamentoAlunos().size();
    }

    private static boolean comLimitacao(Aluno aluno) {
        return Boolean.TRUE.equals(aluno.getAlunoComLimitacoesFisicas());
    }

    /**
     * Retrato da agenda num intervalo, montado com poucas consultas, para responder "quem está livre às X?" sem ir
     * ao banco a cada horário.
     */
    final class Grade {
        private final Aluno aluno;
        private final Especialidade especialidade;
        private final List<Professor> professores;
        private final List<Sala> salas;
        private final Map<Long, List<Ausencia>> ausencias = new HashMap<>();
        private final Map<LocalDateTime, List<Agendamento>> aulasPorHorario;
        private final Set<Long> comAlertaDeAusencia;
        private final Set<LocalDateTime> pedidosDoAluno;

        Grade(Aluno aluno, Especialidade especialidade, LocalDateTime inicio, LocalDateTime fim, LocalDateTime agora) {
            this(aluno, especialidade, inicio, fim, agora, null);
        }

        /** @param ignorarPedido pedido que está sendo confirmado: não conta como horário ocupado do aluno */
        Grade(Aluno aluno, Especialidade especialidade, LocalDateTime inicio, LocalDateTime fim, LocalDateTime agora,
              Long ignorarPedido) {
            this.aluno = aluno;
            this.especialidade = especialidade;
            this.professores = professoresAtivos(especialidade.getId());
            this.salas = salaRepository.findByEspecialidadesId(especialidade.getId());
            for (Professor p : professores) {
                ausencias.put(p.getId(), ausenciaRepository.findByProfessorId(p.getId()));
            }
            List<Agendamento> aulas = agendamentoRepository.buscarAgendamentosPorIntervalo(inicio, fim);
            this.aulasPorHorario = aulas.stream().filter(a -> a.getDataHora() != null)
                    .collect(Collectors.groupingBy(Agendamento::getDataHora));
            List<Long> ids = aulas.stream().map(Agendamento::getId).toList();
            this.comAlertaDeAusencia = ids.isEmpty() ? Set.of()
                    : conflitoRepository.findByAgendamentoIdInAndStatus(ids, StatusConflitoAusencia.PENDENTE).stream()
                    .map(ConflitoAusencia::getAgendamentoId).collect(Collectors.toSet());
            this.pedidosDoAluno = solicitacaoRepository.findByAlunoIdAndStatusAndDataHoraAfter(
                            aluno.getId(), StatusSolicitacaoAgendamento.PENDENTE, agora).stream()
                    .filter(s -> !s.getId().equals(ignorarPedido))
                    .map(SolicitacaoAgendamento::getDataHora).collect(Collectors.toSet());
        }

        private List<Agendamento> aulas(LocalDateTime dataHora) {
            return aulasPorHorario.getOrDefault(dataHora, List.of());
        }

        /** Sem aula nem pedido do aluno no horário. */
        boolean alunoPodeNoHorario(LocalDateTime dataHora) {
            if (pedidosDoAluno.contains(dataHora)) {
                return false;
            }
            return aulas(dataHora).stream().noneMatch(a -> a.getAgendamentoAlunos().stream()
                    .anyMatch(v -> v.getAluno() != null && aluno.getId().equals(v.getAluno().getId())));
        }

        /** Aulas coletivas da especialidade com vaga (inclusive de equipamento adaptado, se o aluno precisa). */
        List<Agendamento> turmasComVaga(LocalDateTime dataHora, Long professorId) {
            return aulas(dataHora).stream()
                    .filter(a -> a.getEspecialidade() != null && especialidade.getId().equals(a.getEspecialidade().getId()))
                    .filter(a -> a.getSala() != null && a.getSala().getQuantidadeMaximaAlunos() != null
                            && a.getSala().getQuantidadeMaximaAlunos() > 1 && vagas(a) > 0)
                    .filter(a -> a.getProfessor() != null && !Boolean.FALSE.equals(a.getProfessor().getStatus()))
                    .filter(a -> professorId == null || professorId.equals(a.getProfessor().getId()))
                    .filter(a -> !comAlertaDeAusencia.contains(a.getId()))
                    .filter(a -> !comLimitacao(aluno) || cabeComLimitacao(a))
                    .sorted(Comparator.comparing(Agendamento::getId))
                    .toList();
        }

        private boolean cabeComLimitacao(Agendamento aula) {
            long jaUsando = aula.getAgendamentoAlunos().stream().map(AgendamentoAluno::getAluno)
                    .filter(Objects::nonNull).filter(SolicitacaoAgendamentoService::comLimitacao).count();
            Integer equipamentos = aula.getSala().getQuantidadeEquipamentosPCD();
            return equipamentos != null && jaUsando < equipamentos;
        }

        /** Professores da especialidade sem aula e sem ausência no horário. */
        List<Professor> professoresLivres(LocalDateTime dataHora, Long professorId) {
            Set<Long> ocupados = aulas(dataHora).stream().filter(a -> a.getProfessor() != null)
                    .map(a -> a.getProfessor().getId()).collect(Collectors.toSet());
            return professores.stream()
                    .filter(p -> professorId == null || professorId.equals(p.getId()))
                    .filter(p -> !ocupados.contains(p.getId()))
                    .filter(p -> ausencias.getOrDefault(p.getId(), List.of()).stream()
                            .noneMatch(a -> AusenciaRegra.cobre(a, dataHora)))
                    .toList();
        }

        /** Salas da especialidade vazias no horário, maiores primeiro (para outros alunos poderem entrar depois). */
        List<Sala> salasLivres(LocalDateTime dataHora) {
            Set<Long> ocupadas = aulas(dataHora).stream().filter(a -> a.getSala() != null)
                    .map(a -> a.getSala().getId()).collect(Collectors.toSet());
            return salas.stream()
                    .filter(s -> !ocupadas.contains(s.getId()))
                    .filter(s -> !comLimitacao(aluno)
                            || (s.getQuantidadeEquipamentosPCD() != null && s.getQuantidadeEquipamentosPCD() > 0))
                    .sorted(Comparator.comparing((Sala s) -> s.getQuantidadeMaximaAlunos() == null ? 0 : s.getQuantidadeMaximaAlunos())
                            .reversed().thenComparing(Sala::getId))
                    .toList();
        }
    }
}
