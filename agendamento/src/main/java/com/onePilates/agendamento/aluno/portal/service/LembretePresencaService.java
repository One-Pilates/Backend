package com.onePilates.agendamento.aluno.portal.service;

import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.email.dto.EmailRequestDTO;
import com.onePilates.agendamento.email.dto.LembretePresencaAlunoEmailDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.enums.TipoEmail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lembrete no app (sininho e push) e por e-mail: quando faltam 48h (ou menos) para a aula e o aluno ainda não confirmou presença,
 * pede que ele confirme no aplicativo ou fale com a secretaria. Cada aula gera no máximo um lembrete.
 */
@Service
public class LembretePresencaService {

    private static final Logger logger = LoggerFactory.getLogger(LembretePresencaService.class);

    public static final Duration ANTECEDENCIA = Duration.ofHours(48);

    private final AgendamentoAlunoRepository agendamentoAlunoRepository;
    private final RabbitMQProducer rabbitMQ;
    private final NotificacaoService notificacaoService;

    public LembretePresencaService(AgendamentoAlunoRepository agendamentoAlunoRepository, RabbitMQProducer rabbitMQ,
                                   NotificacaoService notificacaoService) {
        this.agendamentoAlunoRepository = agendamentoAlunoRepository;
        this.rabbitMQ = rabbitMQ;
        this.notificacaoService = notificacaoService;
    }

    /** @return quantos lembretes foram enfileirados */
    @Transactional
    public int enviarPendentes() {
        return enviarPendentes(LocalDateTime.now());
    }

    int enviarPendentes(LocalDateTime agora) {
        List<AgendamentoAluno> pendentes =
                agendamentoAlunoRepository.pendentesDeLembrete(agora, agora.plus(ANTECEDENCIA));
        int enviados = 0;
        for (AgendamentoAluno vinculo : pendentes) {
            Aluno aluno = vinculo.getAluno();
            // sininho + push do celular: sempre, uma vez por aula
            notificacaoService.lembreteConfirmacao(vinculo);
            if (aluno.getEmail() != null && !aluno.getEmail().isBlank()) {
                try {
                    rabbitMQ.enviarPraFilaDeEmails(montarEmail(aluno, vinculo.getAgendamento()));
                } catch (Exception e) {
                    // a notificação do app já saiu; o e-mail é complemento e não é reenviado
                    logger.warn("Lembrete de presença por e-mail não enfileirado (aluno {}, aula {}): {}",
                            aluno.getId(), vinculo.getAgendamento().getId(), e.getMessage());
                }
            }
            vinculo.setLembreteEnviadoEm(agora);
            agendamentoAlunoRepository.save(vinculo);
            enviados++;
        }
        if (enviados > 0) {
            logger.info("{} lembrete(s) de confirmação de presença enfileirado(s)", enviados);
        }
        return enviados;
    }

    private EmailRequestDTO montarEmail(Aluno aluno, Agendamento agendamento) {
        LembretePresencaAlunoEmailDTO payload = new LembretePresencaAlunoEmailDTO();
        payload.setNomeAluno(aluno.getNome());
        payload.setNomeProfessor(agendamento.getProfessor().getNome());
        payload.setNomeSala(agendamento.getSala().getNome());
        payload.setNomeEspecialidade(agendamento.getEspecialidade().getNome());
        payload.setDataHoraAgendamento(agendamento.getDataHora().toString());

        EmailRequestDTO email = new EmailRequestDTO();
        email.setTypeEmail(TipoEmail.LEMBRETE_PRESENCA_ALUNO);
        email.setDestinatario(aluno.getEmail());
        email.setPayload(payload);
        return email;
    }
}
