package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Pedido de aula feito pelo aluno quando não há turma com vaga no horário. Guarda ids sem chave estrangeira e os
 * nomes da época, para o registro continuar legível mesmo se o aluno, o professor ou a aula forem excluídos.
 */
@Entity
@Table(name = "solicitacao_agendamento", indexes = {
        @Index(name = "idx_solicitacao_status_data", columnList = "status, data_hora"),
        @Index(name = "idx_solicitacao_aluno", columnList = "aluno_id, status")})
public class SolicitacaoAgendamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "aluno_id", nullable = false)
    private Long alunoId;

    @Column(length = 120)
    private String alunoNome;

    @Column(nullable = false)
    private Long especialidadeId;

    @Column(length = 120)
    private String especialidadeNome;

    /** Professor que o aluno preferiu; null quando tanto faz. */
    private Long professorId;

    @Column(length = 120)
    private String professorNome;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    @Column(length = 300)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private StatusSolicitacaoAgendamento status = StatusSolicitacaoAgendamento.PENDENTE;

    /** Aula criada na confirmação. */
    private Long agendamentoId;

    @Column(nullable = false)
    private LocalDateTime criadoEm;

    private LocalDateTime respondidoEm;

    @Column(length = 120)
    private String respondidoPor;

    @Column(length = 300)
    private String resposta;

    public SolicitacaoAgendamento() {
    }

    public SolicitacaoAgendamento(Aluno aluno, Especialidade especialidade, Professor professor,
                                  LocalDateTime dataHora, String observacao, LocalDateTime agora) {
        this.alunoId = aluno.getId();
        this.alunoNome = aluno.getNome();
        this.especialidadeId = especialidade.getId();
        this.especialidadeNome = especialidade.getNome();
        if (professor != null) {
            this.professorId = professor.getId();
            this.professorNome = professor.getNome();
        }
        this.dataHora = dataHora;
        this.observacao = cortar(observacao);
        this.criadoEm = agora;
    }

    public boolean isPendente() {
        return status == StatusSolicitacaoAgendamento.PENDENTE;
    }

    public void encerrar(StatusSolicitacaoAgendamento novoStatus, String autor, String resposta, LocalDateTime agora) {
        this.status = novoStatus;
        this.respondidoPor = autor;
        this.resposta = cortar(resposta);
        this.respondidoEm = agora;
    }

    private static String cortar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String t = texto.trim();
        return t.length() <= 300 ? t : t.substring(0, 300);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAlunoId() { return alunoId; }
    public String getAlunoNome() { return alunoNome; }
    public Long getEspecialidadeId() { return especialidadeId; }
    public String getEspecialidadeNome() { return especialidadeNome; }
    public Long getProfessorId() { return professorId; }
    public String getProfessorNome() { return professorNome; }
    public LocalDateTime getDataHora() { return dataHora; }
    public String getObservacao() { return observacao; }
    public StatusSolicitacaoAgendamento getStatus() { return status; }
    public Long getAgendamentoId() { return agendamentoId; }
    public void setAgendamentoId(Long agendamentoId) { this.agendamentoId = agendamentoId; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public LocalDateTime getRespondidoEm() { return respondidoEm; }
    public String getRespondidoPor() { return respondidoPor; }
    public String getResposta() { return resposta; }
}
