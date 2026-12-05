package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.HistoricoAula;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Parte do controle de conflitos que o AgendamentoService usa ao editar ou excluir uma aula: saber se a aula está
 * em conflito, encerrar o conflito e gravar o histórico. Fica separada do ConflitoAusenciaService para não
 * haver dependência circular (aquele serviço usa o AgendamentoService para trocar o professor e cancelar).
 */
@Component
public class RegistroConflitos {

    public static final String SISTEMA = "Sistema";

    private final ConflitoAusenciaRepository conflitoRepository;
    private final HistoricoAulaRepository historicoRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final NotificacaoService notificacaoService;
    private final Clock clock;

    @Autowired
    public RegistroConflitos(ConflitoAusenciaRepository conflitoRepository, HistoricoAulaRepository historicoRepository,
                             FuncionarioRepository funcionarioRepository, NotificacaoService notificacaoService) {
        this(conflitoRepository, historicoRepository, funcionarioRepository, notificacaoService, Clock.systemDefaultZone());
    }

    RegistroConflitos(ConflitoAusenciaRepository conflitoRepository, HistoricoAulaRepository historicoRepository,
                      FuncionarioRepository funcionarioRepository, NotificacaoService notificacaoService, Clock clock) {
        this.conflitoRepository = conflitoRepository;
        this.historicoRepository = historicoRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.notificacaoService = notificacaoService;
        this.clock = clock;
    }

    public Optional<ConflitoAusencia> pendente(Long agendamentoId) {
        if (agendamentoId == null) {
            return Optional.empty();
        }
        return conflitoRepository.findFirstByAgendamentoIdAndStatus(agendamentoId, StatusConflitoAusencia.PENDENTE);
    }

    /**
     * Depois de uma edição bem-sucedida. Se a aula estava em conflito, a edição o resolve: ou trocou o professor
     * (substituto designado), ou o validador aceitou o mesmo professor num horário fora da ausência.
     */
    public void aulaAtualizada(Agendamento aula, Professor professorAntigo, boolean professorTrocado,
                               Optional<ConflitoAusencia> conflito) {
        String autor = autorAtual();
        LocalDateTime agora = LocalDateTime.now(clock);
        if (professorTrocado) {
            String detalhe = "Professor trocado de " + professorAntigo.getNome() + " para " + aula.getProfessor().getNome()
                    + (conflito.isPresent() ? ", porque " + professorAntigo.getNome() + " estará ausente." : ".");
            historicoRepository.save(new HistoricoAula(aula.getId(), AcaoHistoricoAula.PROFESSOR_TROCADO, autor, detalhe, agora));
        }
        if (conflito.isEmpty()) {
            return;
        }
        ConflitoAusencia c = conflito.get();
        if (professorTrocado) {
            c.encerrar(StatusConflitoAusencia.SUBSTITUIDO, autor, "Substituído por " + aula.getProfessor().getNome(), agora);
            notificacaoService.professorSubstituido(aula, professorAntigo.getNome());
        } else {
            c.encerrar(StatusConflitoAusencia.RESOLVIDO, autor, "Aula remarcada para fora da ausência", agora);
            historicoRepository.save(new HistoricoAula(aula.getId(), AcaoHistoricoAula.CONFLITO_RESOLVIDO, autor,
                    "Aula remarcada para um horário fora da ausência de " + c.getProfessorAusenteNome() + ".", agora));
        }
        conflitoRepository.save(c);
    }

    /** Aula excluída: pela equipe, pelo prazo vencido ou pelo aviso em cima da hora. */
    public void aulaExcluida(Agendamento aula, Optional<ConflitoAusencia> conflito, String motivo) {
        String autor = autorAtual();
        LocalDateTime agora = LocalDateTime.now(clock);
        String detalhe = motivo == null || motivo.isBlank() ? "Aula excluída pela equipe." : motivo;
        historicoRepository.save(new HistoricoAula(aula.getId(), AcaoHistoricoAula.CANCELADA, autor, detalhe, agora));
        conflito.ifPresent(c -> {
            c.encerrar(StatusConflitoAusencia.CANCELADA, autor, detalhe, agora);
            conflitoRepository.save(c);
        });
    }

    public void registrar(Long agendamentoId, AcaoHistoricoAula acao, String detalhe) {
        historicoRepository.save(new HistoricoAula(agendamentoId, acao, autorAtual(), detalhe, LocalDateTime.now(clock)));
    }

    /** Nome de quem fez a ação; sem usuário logado (rotina agendada) é "Sistema". */
    public String autorAtual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            return SISTEMA;
        }
        return funcionarioRepository.findByEmail(auth.getName()).map(Funcionario::getNome).orElse(SISTEMA);
    }
}
