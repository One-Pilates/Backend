package com.onePilates.agendamento.notificacao.service;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.DispositivoPush;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.Notificacao;
import com.onePilates.agendamento.model.SolicitacaoAgendamento;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.model.enums.TipoDestinatario;
import com.onePilates.agendamento.model.enums.TipoNotificacao;
import com.onePilates.agendamento.notificacao.dto.NotificacaoDTO;
import com.onePilates.agendamento.notificacao.repository.DispositivoPushRepository;
import com.onePilates.agendamento.notificacao.repository.NotificacaoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Notificações do sininho e push do celular.
 * <ul>
 *   <li>Aula agendada ou cancelada pelo estúdio: professor e alunos da aula.</li>
 *   <li>48h antes: o aluno é lembrado de confirmar presença (e da regra das 24h).</li>
 *   <li>Aluno confirmou ou cancelou presença, professor informou ausência: secretaria e administração.</li>
 * </ul>
 */
@Service
public class NotificacaoService {

    static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");
    static final Set<Role> GESTAO = Set.of(Role.SECRETARIA, Role.ADMINISTRADOR);
    static final String REGRA_24H =
            "Cancelamentos feitos com pelo menos 24 horas de antecedência não descontam créditos.";

    private final NotificacaoRepository notificacaoRepository;
    private final DispositivoPushRepository dispositivoRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final AlunoRepository alunoRepository;
    private final ExpoPushClient push;
    private final Clock clock;

    @Autowired
    public NotificacaoService(NotificacaoRepository notificacaoRepository, DispositivoPushRepository dispositivoRepository,
                              FuncionarioRepository funcionarioRepository, AlunoRepository alunoRepository,
                              ExpoPushClient push) {
        this(notificacaoRepository, dispositivoRepository, funcionarioRepository, alunoRepository, push,
                Clock.systemDefaultZone());
    }

    NotificacaoService(NotificacaoRepository notificacaoRepository, DispositivoPushRepository dispositivoRepository,
                       FuncionarioRepository funcionarioRepository, AlunoRepository alunoRepository,
                       ExpoPushClient push, Clock clock) {
        this.notificacaoRepository = notificacaoRepository;
        this.dispositivoRepository = dispositivoRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.alunoRepository = alunoRepository;
        this.push = push;
        this.clock = clock;
    }

    // ------------------------------------------------------------- eventos

    public void aulaAgendada(Agendamento aula) {
        String quando = descreverAula(aula);
        int alunos = aula.getAgendamentoAlunos() == null ? 0 : aula.getAgendamentoAlunos().size();
        if (aula.getProfessor() != null) {
            criar(TipoDestinatario.FUNCIONARIO, aula.getProfessor().getId(), TipoNotificacao.AULA_AGENDADA,
                    "Nova aula na sua agenda", quando + (alunos > 0 ? ", com " + alunos + " aluno(s)." : "."), aula.getId());
        }
        for (Aluno aluno : alunosDa(aula)) {
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.AULA_AGENDADA,
                    "Aula agendada", quando + comProfessor(aula) + ".", aula.getId());
        }
    }

    /** Aula criada ao confirmar o pedido do aluno: o professor recebe a aula e o aluno, a confirmação do pedido. */
    public void aulaAgendadaPorSolicitacao(Agendamento aula) {
        String quando = descreverAula(aula);
        if (aula.getProfessor() != null) {
            criar(TipoDestinatario.FUNCIONARIO, aula.getProfessor().getId(), TipoNotificacao.AULA_AGENDADA,
                    "Nova aula na sua agenda", quando + ", pedida pelo aluno.", aula.getId());
        }
        for (Aluno aluno : alunosDa(aula)) {
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.SOLICITACAO_CONFIRMADA,
                    "Solicitação confirmada", "Sua aula de " + quando + comProfessor(aula) + " está marcada. "
                            + REGRA_24H, aula.getId());
        }
    }

    /** Aluno pediu uma aula fora de turma com vaga: a gestão confirma ou recusa. */
    public void solicitacaoRecebida(SolicitacaoAgendamento s) {
        paraGestao(TipoNotificacao.SOLICITACAO_AGENDAMENTO, "Solicitação de aula",
                s.getAlunoNome() + " pediu uma aula de " + s.getEspecialidadeNome() + " em "
                        + s.getDataHora().format(DATA_HORA)
                        + (s.getProfessorNome() == null ? "" : " com " + s.getProfessorNome())
                        + ". Confirme ou recuse na agenda.",
                null);
    }

    public void solicitacaoRecusada(SolicitacaoAgendamento s) {
        String motivo = s.getResposta() == null ? ""
                : " Motivo: " + s.getResposta() + (s.getResposta().matches(".*[.!?]$") ? "" : ".");
        criar(TipoDestinatario.ALUNO, s.getAlunoId(), TipoNotificacao.SOLICITACAO_RECUSADA, "Solicitação recusada",
                "Seu pedido de aula de " + s.getEspecialidadeNome() + " em " + s.getDataHora().format(DATA_HORA)
                        + " não pôde ser confirmado." + motivo + " Nenhum crédito foi usado.",
                null);
    }

    public void solicitacaoExpirada(SolicitacaoAgendamento s) {
        criar(TipoDestinatario.ALUNO, s.getAlunoId(), TipoNotificacao.SOLICITACAO_RECUSADA, "Solicitação não confirmada",
                "Seu pedido de aula de " + s.getEspecialidadeNome() + " em " + s.getDataHora().format(DATA_HORA)
                        + " não foi confirmado a tempo. Nenhum crédito foi usado; você pode pedir outro horário.",
                null);
    }

    /** Alunos incluídos numa aula que já existia recebem "aula agendada"; os retirados, "aula cancelada". */
    public void alunosAlterados(Agendamento aula, List<Aluno> incluidos, List<Aluno> retirados) {
        String quando = descreverAula(aula);
        for (Aluno aluno : incluidos) {
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.AULA_AGENDADA,
                    "Aula agendada", quando + comProfessor(aula) + ".", aula.getId());
        }
        for (Aluno aluno : retirados) {
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.AULA_CANCELADA, "Aula cancelada",
                    "Você foi retirado da aula de " + quando + ". Se ela tinha sido descontada, o crédito voltou para o seu pacote.", aula.getId());
        }
    }

    /** @param devolvida por aluno, se o crédito voltou ao pacote (pode faltar quem não tinha débito) */
    public void aulaCancelada(Agendamento aula, Map<Long, Boolean> devolvida) {
        aulaCancelada(aula, devolvida, false);
    }

    /**
     * @param porAusenciaDoProfessor o professor ausente não é avisado (ele já sabe e saiu dessas aulas) e o aluno
     *                               fica sabendo o motivo
     */
    public void aulaCancelada(Agendamento aula, Map<Long, Boolean> devolvida, boolean porAusenciaDoProfessor) {
        String texto = "A aula de " + descreverAula(aula) + " foi cancelada."
                + (porAusenciaDoProfessor ? " O professor não poderá comparecer e não houve substituto." : "");
        if (aula.getProfessor() != null && !porAusenciaDoProfessor) {
            criar(TipoDestinatario.FUNCIONARIO, aula.getProfessor().getId(), TipoNotificacao.AULA_CANCELADA,
                    "Aula cancelada", texto, aula.getId());
        }
        for (Aluno aluno : alunosDa(aula)) {
            boolean voltou = devolvida != null && Boolean.TRUE.equals(devolvida.get(aluno.getId()));
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.AULA_CANCELADA, "Aula cancelada",
                    texto + (voltou ? " O crédito voltou para o seu pacote." : ""), aula.getId());
        }
    }

    /** Ausência registrada em cima de aulas já marcadas: a gestão precisa designar substitutos (ou já houve cancelamento). */
    public void conflitosAusencia(String professor, List<ConflitoAusencia> pendentes, List<ConflitoAusencia> canceladas) {
        if (!pendentes.isEmpty()) {
            paraGestao(TipoNotificacao.SUBSTITUTO_NECESSARIO, "Aulas sem professor",
                    professor + " estará ausente em " + pendentes.size() + " aula(s) já marcada(s): " + listar(pendentes)
                            + ". Designe um substituto na agenda; sem substituto até o prazo, a aula é cancelada.",
                    pendentes.get(0).getAgendamentoId());
        }
        if (!canceladas.isEmpty()) {
            paraGestao(TipoNotificacao.AULA_CANCELADA, "Aulas canceladas por ausência",
                    professor + " avisou a ausência em cima da hora e " + canceladas.size() + " aula(s) foram canceladas: "
                            + listar(canceladas) + ". Os alunos foram avisados e o crédito voltou ao pacote.",
                    null);
        }
    }

    public void lembreteSubstituicao(ConflitoAusencia c) {
        paraGestao(TipoNotificacao.LEMBRETE_SUBSTITUTO, "Falta designar substituto",
                "A aula de " + c.getDataHoraAula().format(DATA_HORA) + " (" + c.getDescricaoAula() + ") continua sem professor, porque "
                        + c.getProfessorAusenteNome() + " estará ausente. Se ninguém for designado até "
                        + c.getPrazo().format(DATA_HORA) + ", ela será cancelada.",
                c.getAgendamentoId());
    }

    public void aulaCanceladaSemSubstituto(ConflitoAusencia c) {
        paraGestao(TipoNotificacao.AULA_CANCELADA, "Aula cancelada sem substituto",
                "A aula de " + c.getDataHoraAula().format(DATA_HORA) + " (" + c.getDescricaoAula()
                        + ") foi cancelada porque ninguém substituiu " + c.getProfessorAusenteNome()
                        + " até o prazo. Os alunos foram avisados e o crédito voltou ao pacote.",
                c.getAgendamentoId());
    }

    /** Substituto designado: os alunos ficam sabendo quem dará a aula e o novo professor recebe a aula na agenda. */
    public void professorSubstituido(Agendamento aula, String professorAusente) {
        String quando = descreverAula(aula);
        String novo = aula.getProfessor() == null ? "outro professor" : aula.getProfessor().getNome();
        for (Aluno aluno : alunosDa(aula)) {
            criar(TipoDestinatario.ALUNO, aluno.getId(), TipoNotificacao.PROFESSOR_SUBSTITUIDO, "Troca de professor",
                    "Sua aula de " + quando + " agora será com " + novo + ". " + professorAusente
                            + " não poderá comparecer.", aula.getId());
        }
        if (aula.getProfessor() != null) {
            int alunos = alunosDa(aula).size();
            criar(TipoDestinatario.FUNCIONARIO, aula.getProfessor().getId(), TipoNotificacao.AULA_AGENDADA,
                    "Nova aula na sua agenda", quando + ", substituindo " + professorAusente
                            + (alunos > 0 ? ", com " + alunos + " aluno(s)." : "."), aula.getId());
        }
    }

    private static String listar(List<ConflitoAusencia> conflitos) {
        StringBuilder sb = new StringBuilder();
        int mostrados = Math.min(conflitos.size(), 4);
        for (int i = 0; i < mostrados; i++) {
            ConflitoAusencia c = conflitos.get(i);
            if (i > 0) {
                sb.append("; ");
            }
            sb.append(c.getDataHoraAula().format(DATA_HORA)).append(" (").append(c.getDescricaoAula()).append(')');
        }
        if (conflitos.size() > mostrados) {
            sb.append(" e mais ").append(conflitos.size() - mostrados);
        }
        return sb.toString();
    }

    public void lembreteConfirmacao(AgendamentoAluno vinculo) {
        Agendamento aula = vinculo.getAgendamento();
        criar(TipoDestinatario.ALUNO, vinculo.getAluno().getId(), TipoNotificacao.CONFIRMAR_PRESENCA,
                "Confirme sua presença",
                "Sua aula de " + descreverAula(aula) + comProfessor(aula) + " está chegando. "
                        + "Confirme a presença no app. " + REGRA_24H,
                aula.getId());
    }

    public void alunoConfirmouPresenca(Aluno aluno, Agendamento aula) {
        paraGestao(TipoNotificacao.PRESENCA_CONFIRMADA, "Presença confirmada",
                aluno.getNome() + " confirmou presença na aula de " + descreverAula(aula) + comProfessor(aula) + ".",
                aula.getId());
    }

    public void alunoCancelouPresenca(Aluno aluno, Agendamento aula, boolean foraDoPrazo) {
        String texto = aluno.getNome() + " cancelou a presença na aula de " + descreverAula(aula) + comProfessor(aula)
                + (foraDoPrazo ? ". Cancelou com menos de 24h: o crédito foi descontado."
                : ". Cancelou com 24h ou mais: o crédito não foi descontado.");
        paraGestao(TipoNotificacao.PRESENCA_CANCELADA, "Aluno cancelou a presença", texto, aula.getId());
        if (aula.getProfessor() != null) {
            criar(TipoDestinatario.FUNCIONARIO, aula.getProfessor().getId(), TipoNotificacao.PRESENCA_CANCELADA,
                    "Aluno cancelou a presença", texto, aula.getId());
        }
    }

    public void ausenciaProfessor(Ausencia ausencia) {
        String nome = ausencia.getProfessor() == null ? "Um professor" : ausencia.getProfessor().getNome();
        StringBuilder texto = new StringBuilder(nome).append(" informou ausência");
        if (ausencia.getDataInicio() != null) {
            texto.append(" de ").append(ausencia.getDataInicio().format(DATA_HORA));
            if (ausencia.getDataFim() != null) {
                texto.append(" até ").append(ausencia.getDataFim().format(DATA_HORA));
            }
        } else if (ausencia.getDiaSemanaInicio() != null) {
            texto.append(" (").append(ausencia.getDiaSemanaInicio());
            if (ausencia.getDiaSemanaFim() != null && ausencia.getDiaSemanaFim() != ausencia.getDiaSemanaInicio()) {
                texto.append(" a ").append(ausencia.getDiaSemanaFim());
            }
            texto.append(")");
        }
        texto.append('.');
        if (ausencia.getMotivo() != null && !ausencia.getMotivo().isBlank()) {
            texto.append(" Motivo: ").append(ausencia.getMotivo().trim());
        }
        paraGestao(TipoNotificacao.AUSENCIA_PROFESSOR, "Ausência de professor", texto.toString(), null);
    }

    // ------------------------------------------------------------- leitura

    @Transactional(readOnly = true)
    public List<NotificacaoDTO> listar(Authentication auth) {
        Destinatario d = destinatario(auth);
        return notificacaoRepository.findTop50ByDestinatarioTipoAndDestinatarioIdOrderByIdDesc(d.tipo(), d.id())
                .stream().map(NotificacaoDTO::de).toList();
    }

    @Transactional(readOnly = true)
    public long contarNaoLidas(Authentication auth) {
        Destinatario d = destinatario(auth);
        return notificacaoRepository.countByDestinatarioTipoAndDestinatarioIdAndLidaFalse(d.tipo(), d.id());
    }

    @Transactional
    public void marcarComoLida(Authentication auth, Long id) {
        Destinatario d = destinatario(auth);
        Notificacao n = notificacaoRepository.findByIdAndDestinatarioTipoAndDestinatarioId(id, d.tipo(), d.id())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Notificação não encontrada"));
        if (!n.isLida()) {
            n.setLida(true);
            notificacaoRepository.save(n);
        }
    }

    @Transactional
    public int marcarTodasComoLidas(Authentication auth) {
        Destinatario d = destinatario(auth);
        return notificacaoRepository.marcarTodasComoLidas(d.tipo(), d.id());
    }

    // ---------------------------------------------------------- dispositivos

    /** Registra (ou passa para este usuário) o token do celular. */
    @Transactional
    public void registrarDispositivo(Authentication auth, String token) {
        if (!tokenValido(token)) {
            throw new OperacaoInvalidaException("Token de push inválido");
        }
        Destinatario d = destinatario(auth);
        DispositivoPush disp = dispositivoRepository.findByToken(token.trim())
                .orElseGet(() -> new DispositivoPush(token.trim()));
        disp.vincular(d.tipo(), d.id(), LocalDateTime.now(clock));
        dispositivoRepository.save(disp);
    }

    /** No logout: o aparelho deixa de receber push deste usuário. */
    @Transactional
    public void removerDispositivo(Authentication auth, String token) {
        Destinatario d = destinatario(auth);
        if (token == null) {
            return;
        }
        dispositivoRepository.findByToken(token.trim())
                .filter(disp -> disp.getDestinatarioTipo() == d.tipo() && d.id().equals(disp.getDestinatarioId()))
                .ifPresent(dispositivoRepository::delete);
    }

    static boolean tokenValido(String token) {
        if (token == null) {
            return false;
        }
        String t = token.trim();
        return t.length() <= 200 && (t.startsWith("ExponentPushToken[") || t.startsWith("ExpoPushToken["))
                && t.endsWith("]");
    }

    // -------------------------------------------------------------- internos

    record Destinatario(TipoDestinatario tipo, Long id) {
    }

    Destinatario destinatario(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            throw new EntidadeNaoEncontradaException("Usuário não encontrado");
        }
        if (UsuarioLogado.temPerfil(auth, Role.ALUNO)) {
            Aluno aluno = alunoRepository.findByEmail(auth.getName())
                    .orElseThrow(() -> new EntidadeNaoEncontradaException("Usuário não encontrado"));
            return new Destinatario(TipoDestinatario.ALUNO, aluno.getId());
        }
        Funcionario f = funcionarioRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Usuário não encontrado"));
        return new Destinatario(TipoDestinatario.FUNCIONARIO, f.getId());
    }

    private void paraGestao(TipoNotificacao tipo, String titulo, String texto, Long agendamentoId) {
        for (Funcionario f : funcionarioRepository.findByRoleIn(GESTAO)) {
            if (!Boolean.FALSE.equals(f.getStatus())) {
                criar(TipoDestinatario.FUNCIONARIO, f.getId(), tipo, titulo, texto, agendamentoId);
            }
        }
    }

    Notificacao criar(TipoDestinatario tipo, Long destinatarioId, TipoNotificacao tipoNotificacao,
                      String titulo, String mensagem, Long agendamentoId) {
        Notificacao n = notificacaoRepository.save(new Notificacao(tipo, destinatarioId, tipoNotificacao, titulo,
                limitar(mensagem, 500), agendamentoId, LocalDateTime.now(clock)));
        aposCommit(() -> enviarPush(n));
        return n;
    }

    private void enviarPush(Notificacao n) {
        List<String> tokens = dispositivoRepository
                .findByDestinatarioTipoAndDestinatarioId(n.getDestinatarioTipo(), n.getDestinatarioId())
                .stream().map(DispositivoPush::getToken).toList();
        if (tokens.isEmpty()) {
            return;
        }
        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("notificacaoId", n.getId());
        dados.put("tipo", n.getTipo().name());
        dados.put("agendamentoId", n.getAgendamentoId());
        push.enviar(tokens, n.getTitulo(), n.getMensagem(), dados);
    }

    /** Push só depois que a transação gravou; se ela desfizer, ninguém recebe aviso de algo que não aconteceu. */
    static void aposCommit(Runnable acao) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    acao.run();
                }
            });
        } else {
            acao.run();
        }
    }

    static String limitar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }

    static String descreverAula(Agendamento aula) {
        String esp = aula.getEspecialidade() == null ? "aula" : aula.getEspecialidade().getNome();
        String quando = aula.getDataHora() == null ? "" : " em " + aula.getDataHora().format(DATA_HORA);
        String sala = aula.getSala() == null ? "" : " (" + aula.getSala().getNome() + ")";
        return esp + quando + sala;
    }

    private static String comProfessor(Agendamento aula) {
        return aula.getProfessor() == null ? "" : " com " + aula.getProfessor().getNome();
    }

    private static List<Aluno> alunosDa(Agendamento aula) {
        if (aula.getAgendamentoAlunos() == null) {
            return List.of();
        }
        return aula.getAgendamentoAlunos().stream().map(AgendamentoAluno::getAluno).filter(a -> a != null).toList();
    }
}
