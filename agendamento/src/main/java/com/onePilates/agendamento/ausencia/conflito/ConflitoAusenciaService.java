package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.ausencia.conflito.dto.ConflitoAusenciaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.HistoricoAulaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.SubstitutoDTO;
import com.onePilates.agendamento.ausencia.repository.AusenciaRepository;
import com.onePilates.agendamento.ausencia.service.AusenciaRegra;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Regra de conflito entre a ausência de um professor e aulas que ele já tinha marcadas.
 * <ol>
 *   <li>Ao registrar a ausência, cada aula futura coberta por ela ganha um alerta (conflito PENDENTE) e a gestão é avisada.</li>
 *   <li>O prazo para designar um substituto é {@code app.ausencia.prazo-horas} (48h) antes da aula. Se o aviso chegou
 *       depois disso, o prazo passa a ser {@code app.ausencia.prazo-curto-horas} (12h) antes; se nem isso cabe, a aula
 *       é cancelada na hora.</li>
 *   <li>Lembrete à gestão {@code app.ausencia.lembrete-horas} (24h) antes do prazo; vencido o prazo sem substituto,
 *       a rotina agendada cancela a aula, devolve o crédito e avisa alunos e gestão.</li>
 *   <li>O professor ausente sai dessas aulas: não recebe mais avisos delas e não pode desfazer a ausência sozinho
 *       enquanto houver aula pendente.</li>
 * </ol>
 */
@Service
public class ConflitoAusenciaService {

    private static final Logger logger = LoggerFactory.getLogger(ConflitoAusenciaService.class);
    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");

    private final ConflitoAusenciaRepository conflitoRepository;
    private final HistoricoAulaRepository historicoRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final AusenciaRepository ausenciaRepository;
    private final ProfessorRepository professorRepository;
    private final AgendamentoService agendamentoService;
    private final RegistroConflitos registro;
    private final NotificacaoService notificacaoService;
    private final Clock clock;

    @Value("${app.ausencia.prazo-horas:48}")
    long prazoHoras = 48;
    @Value("${app.ausencia.prazo-curto-horas:12}")
    long prazoCurtoHoras = 12;
    @Value("${app.ausencia.lembrete-horas:24}")
    long lembreteHoras = 24;

    @Autowired
    public ConflitoAusenciaService(ConflitoAusenciaRepository conflitoRepository, HistoricoAulaRepository historicoRepository,
                                   AgendamentoRepository agendamentoRepository, AusenciaRepository ausenciaRepository,
                                   ProfessorRepository professorRepository, AgendamentoService agendamentoService,
                                   RegistroConflitos registro, NotificacaoService notificacaoService) {
        this(conflitoRepository, historicoRepository, agendamentoRepository, ausenciaRepository, professorRepository,
                agendamentoService, registro, notificacaoService, Clock.systemDefaultZone());
    }

    ConflitoAusenciaService(ConflitoAusenciaRepository conflitoRepository, HistoricoAulaRepository historicoRepository,
                            AgendamentoRepository agendamentoRepository, AusenciaRepository ausenciaRepository,
                            ProfessorRepository professorRepository, AgendamentoService agendamentoService,
                            RegistroConflitos registro, NotificacaoService notificacaoService, Clock clock) {
        this.conflitoRepository = conflitoRepository;
        this.historicoRepository = historicoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.ausenciaRepository = ausenciaRepository;
        this.professorRepository = professorRepository;
        this.agendamentoService = agendamentoService;
        this.registro = registro;
        this.notificacaoService = notificacaoService;
        this.clock = clock;
    }

    // ------------------------------------------------------------- ausência registrada, alterada ou removida

    /** @return quantas aulas entraram em conflito (pendentes mais canceladas na hora) */
    @Transactional
    public int detectar(Ausencia ausencia) {
        if (ausencia == null || ausencia.getProfessor() == null) {
            return 0;
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        List<Agendamento> aulas = agendamentoRepository.findByProfessorId(ausencia.getProfessor().getId()).stream()
                .filter(a -> a.getDataHora() != null && a.getDataHora().isAfter(agora))
                .filter(a -> AusenciaRegra.cobre(ausencia, a.getDataHora()))
                .sorted(Comparator.comparing(Agendamento::getDataHora))
                .toList();
        String professor = ausencia.getProfessor().getNome();
        List<ConflitoAusencia> pendentes = new ArrayList<>();
        List<ConflitoAusencia> canceladas = new ArrayList<>();
        for (Agendamento aula : aulas) {
            if (registro.pendente(aula.getId()).isPresent()) {
                continue;
            }
            LocalDateTime prazo = calcularPrazo(aula.getDataHora(), agora);
            ConflitoAusencia conflito = conflitoRepository.save(
                    new ConflitoAusencia(aula, ausencia, prazo == null ? agora : prazo, agora));
            if (prazo == null) {
                agendamentoService.excluirAgendamento(aula.getId(), "Cancelada: " + professor
                        + " avisou a ausência com menos de " + prazoCurtoHoras + "h de antecedência, sem tempo para substituto.");
                canceladas.add(conflito);
            } else {
                registro.registrar(aula.getId(), AcaoHistoricoAula.CONFLITO_AUSENCIA, professor
                        + " estará ausente. Prazo para designar outro professor: " + prazo.format(DATA_HORA) + ".");
                pendentes.add(conflito);
            }
        }
        if (!aulas.isEmpty()) {
            logger.info("Ausência {} do professor {}: {} aula(s) aguardando substituto, {} cancelada(s) na hora",
                    ausencia.getId(), ausencia.getProfessor().getId(), pendentes.size(), canceladas.size());
        }
        notificacaoService.conflitosAusencia(professor, pendentes, canceladas);
        return pendentes.size() + canceladas.size();
    }

    /** null quando nem o prazo curto cabe mais: a aula deve ser cancelada já. */
    LocalDateTime calcularPrazo(LocalDateTime aula, LocalDateTime agora) {
        LocalDateTime padrao = aula.minusHours(prazoHoras);
        if (agora.isBefore(padrao)) {
            return padrao;
        }
        LocalDateTime curto = aula.minusHours(prazoCurtoHoras);
        if (prazoCurtoHoras > 0 && agora.isBefore(curto)) {
            return curto;
        }
        return null;
    }

    /** Ausência editada: o que saiu do período deixa de ser conflito; o que entrou ganha alerta. */
    @Transactional
    public void ausenciaAlterada(Ausencia ausencia) {
        LocalDateTime agora = LocalDateTime.now(clock);
        for (ConflitoAusencia c : conflitoRepository.findByAusenciaIdAndStatus(ausencia.getId(), StatusConflitoAusencia.PENDENTE)) {
            Agendamento aula = agendamentoRepository.findById(c.getAgendamentoId()).orElse(null);
            boolean continua = aula != null && ausencia.getProfessor() != null
                    && Objects.equals(aula.getProfessor().getId(), ausencia.getProfessor().getId())
                    && AusenciaRegra.cobre(ausencia, aula.getDataHora());
            if (!continua) {
                resolver(c, "A ausência foi alterada e a aula ficou fora do período.", agora);
            }
        }
        detectar(ausencia);
    }

    @Transactional
    public void ausenciaRemovida(Integer ausenciaId) {
        LocalDateTime agora = LocalDateTime.now(clock);
        for (ConflitoAusencia c : conflitoRepository.findByAusenciaIdAndStatus(ausenciaId, StatusConflitoAusencia.PENDENTE)) {
            resolver(c, "A ausência foi cancelada; " + c.getProfessorAusenteNome() + " continua na aula.", agora);
        }
    }

    public boolean temPendentes(Integer ausenciaId) {
        return !conflitoRepository.findByAusenciaIdAndStatus(ausenciaId, StatusConflitoAusencia.PENDENTE).isEmpty();
    }

    private void resolver(ConflitoAusencia c, String motivo, LocalDateTime agora) {
        c.encerrar(StatusConflitoAusencia.RESOLVIDO, registro.autorAtual(), motivo, agora);
        conflitoRepository.save(c);
        registro.registrar(c.getAgendamentoId(), AcaoHistoricoAula.CONFLITO_RESOLVIDO, motivo);
    }

    // ------------------------------------------------------------- ações da gestão

    @Transactional(readOnly = true)
    public List<ConflitoAusenciaDTO> pendentes() {
        return conflitoRepository.findByStatusOrderByPrazoAsc(StatusConflitoAusencia.PENDENTE).stream()
                .map(ConflitoAusenciaDTO::de).toList();
    }

    /** Professores ativos, que atendem a especialidade, sem aula e sem ausência no horário. */
    @Transactional(readOnly = true)
    public List<SubstitutoDTO> substitutos(Long conflitoId) {
        ConflitoAusencia c = pendenteOuErro(conflitoId);
        Agendamento aula = aulaDo(c);
        Long especialidadeId = aula.getEspecialidade() == null ? null : aula.getEspecialidade().getId();
        return professorRepository.findAll().stream()
                .filter(p -> !Boolean.FALSE.equals(p.getStatus()))
                .filter(p -> !p.getId().equals(c.getProfessorAusenteId()))
                .filter(p -> especialidadeId == null || atende(p, especialidadeId))
                .filter(p -> !agendamentoRepository.existsByProfessorIdAndDataHoraExcludingId(p.getId(), aula.getDataHora(), aula.getId()))
                .filter(p -> ausenciaRepository.findByProfessorId(p.getId()).stream()
                        .noneMatch(a -> AusenciaRegra.cobre(a, aula.getDataHora())))
                .sorted(Comparator.comparing(Professor::getNome, String.CASE_INSENSITIVE_ORDER))
                .map(p -> new SubstitutoDTO(p.getId(), p.getNome()))
                .toList();
    }

    private static boolean atende(Professor p, Long especialidadeId) {
        return p.getEspecialidades() != null
                && p.getEspecialidades().stream().anyMatch(e -> especialidadeId.equals(e.getId()));
    }

    /** Troca em um toque: passa pela edição normal da aula, que valida e encerra o conflito como SUBSTITUIDO. */
    @Transactional
    public ConflitoAusenciaDTO substituir(Long conflitoId, Long professorId) {
        ConflitoAusencia c = pendenteOuErro(conflitoId);
        if (professorId == null || professorId.equals(c.getProfessorAusenteId())) {
            throw new OperacaoInvalidaException("Escolha um professor diferente do que estará ausente");
        }
        AgendamentoDTO dto = new AgendamentoDTO();
        dto.setProfessorId(professorId);
        agendamentoService.atualizarAgendamento(c.getAgendamentoId(), dto);
        return ConflitoAusenciaDTO.de(conflitoRepository.findById(conflitoId).orElse(c));
    }

    @Transactional
    public void cancelar(Long conflitoId, String motivo) {
        ConflitoAusencia c = pendenteOuErro(conflitoId);
        aulaDo(c);
        String detalhe = "Cancelada pela equipe porque " + c.getProfessorAusenteNome() + " estará ausente."
                + (motivo == null || motivo.isBlank() ? "" : " Motivo: " + motivo.trim());
        agendamentoService.excluirAgendamento(c.getAgendamentoId(), detalhe);
    }

    @Transactional(readOnly = true)
    public List<HistoricoAulaDTO> historico(Long agendamentoId) {
        return historicoRepository.findByAgendamentoIdOrderByIdAsc(agendamentoId).stream().map(HistoricoAulaDTO::de).toList();
    }

    private ConflitoAusencia pendenteOuErro(Long conflitoId) {
        ConflitoAusencia c = conflitoRepository.findById(conflitoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Alerta de ausência não encontrado"));
        if (!c.isPendente()) {
            throw new OperacaoInvalidaException("Este alerta já foi resolvido");
        }
        return c;
    }

    private Agendamento aulaDo(ConflitoAusencia c) {
        return agendamentoRepository.findById(c.getAgendamentoId())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aula não encontrada"));
    }

    // ------------------------------------------------------------- rotina agendada

    public List<Long> vencidos() {
        return conflitoRepository.findByStatusAndPrazoLessThanEqual(StatusConflitoAusencia.PENDENTE, LocalDateTime.now(clock))
                .stream().map(ConflitoAusencia::getId).toList();
    }

    /** Uma transação por aula: uma falha não segura o cancelamento das outras. */
    @Transactional
    public boolean cancelarVencido(Long conflitoId) {
        ConflitoAusencia c = conflitoRepository.findById(conflitoId).orElse(null);
        if (c == null || !c.isPendente()) {
            return false;
        }
        if (!agendamentoRepository.existsById(c.getAgendamentoId())) {
            c.encerrar(StatusConflitoAusencia.CANCELADA, RegistroConflitos.SISTEMA, "A aula não existe mais.", LocalDateTime.now(clock));
            conflitoRepository.save(c);
            return false;
        }
        agendamentoService.excluirAgendamento(c.getAgendamentoId(), "Cancelada automaticamente: ninguém substituiu "
                + c.getProfessorAusenteNome() + " até " + c.getPrazo().format(DATA_HORA) + ".");
        notificacaoService.aulaCanceladaSemSubstituto(c);
        return true;
    }

    /** Lembra a gestão quando faltam {@code lembrete-horas} para o prazo. Alerta criado já dentro dessa janela não repete o aviso. */
    @Transactional
    public int enviarLembretes() {
        LocalDateTime agora = LocalDateTime.now(clock);
        int enviados = 0;
        for (ConflitoAusencia c : conflitoRepository.findByStatusAndLembreteEnviadoEmIsNullAndPrazoLessThanEqual(
                StatusConflitoAusencia.PENDENTE, agora.plusHours(lembreteHoras))) {
            if (c.getPrazo().isAfter(agora) && c.getCriadoEm().isBefore(c.getPrazo().minusHours(lembreteHoras))) {
                notificacaoService.lembreteSubstituicao(c);
                enviados++;
            }
            c.setLembreteEnviadoEm(agora);
            conflitoRepository.save(c);
        }
        return enviados;
    }
}
