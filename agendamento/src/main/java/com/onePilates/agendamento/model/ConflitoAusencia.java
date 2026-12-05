package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Aula que já estava agendada e caiu dentro de uma ausência do professor. Guarda ids sem chave estrangeira
 * e um retrato da aula, porque a aula e a ausência podem ser excluídas e o registro continua no histórico.
 */
@Entity
@Table(name = "conflito_ausencia", indexes = {
        @Index(name = "idx_conflito_agendamento", columnList = "agendamento_id, status"),
        @Index(name = "idx_conflito_status_prazo", columnList = "status, prazo")})
public class ConflitoAusencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agendamento_id", nullable = false)
    private Long agendamentoId;

    @Column(name = "ausencia_id")
    private Integer ausenciaId;

    @Column(nullable = false)
    private Long professorAusenteId;

    @Column(length = 120)
    private String professorAusenteNome;

    @Column(nullable = false)
    private LocalDateTime dataHoraAula;

    @Column(length = 200)
    private String descricaoAula;

    /** Até quando a equipe pode designar um substituto; depois disso a aula é cancelada. */
    @Column(nullable = false)
    private LocalDateTime prazo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private StatusConflitoAusencia status = StatusConflitoAusencia.PENDENTE;

    private LocalDateTime lembreteEnviadoEm;

    @Column(nullable = false)
    private LocalDateTime criadoEm;

    private LocalDateTime resolvidoEm;

    @Column(length = 120)
    private String resolvidoPor;

    @Column(length = 300)
    private String desfecho;

    public ConflitoAusencia() {
    }

    public ConflitoAusencia(Agendamento aula, Ausencia ausencia, LocalDateTime prazo, LocalDateTime agora) {
        this.agendamentoId = aula.getId();
        this.ausenciaId = ausencia == null ? null : ausencia.getId();
        this.professorAusenteId = aula.getProfessor().getId();
        this.professorAusenteNome = aula.getProfessor().getNome();
        this.dataHoraAula = aula.getDataHora();
        String especialidade = aula.getEspecialidade() == null ? "Aula" : aula.getEspecialidade().getNome();
        this.descricaoAula = aula.getSala() == null ? especialidade : especialidade + " na " + aula.getSala().getNome();
        this.prazo = prazo;
        this.criadoEm = agora;
    }

    public boolean isPendente() {
        return status == StatusConflitoAusencia.PENDENTE;
    }

    public void encerrar(StatusConflitoAusencia novoStatus, String autor, String desfecho, LocalDateTime agora) {
        this.status = novoStatus;
        this.resolvidoPor = autor;
        this.desfecho = desfecho == null || desfecho.length() <= 300 ? desfecho : desfecho.substring(0, 300);
        this.resolvidoEm = agora;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAgendamentoId() { return agendamentoId; }
    public void setAgendamentoId(Long agendamentoId) { this.agendamentoId = agendamentoId; }
    public Integer getAusenciaId() { return ausenciaId; }
    public void setAusenciaId(Integer ausenciaId) { this.ausenciaId = ausenciaId; }
    public Long getProfessorAusenteId() { return professorAusenteId; }
    public void setProfessorAusenteId(Long professorAusenteId) { this.professorAusenteId = professorAusenteId; }
    public String getProfessorAusenteNome() { return professorAusenteNome; }
    public void setProfessorAusenteNome(String professorAusenteNome) { this.professorAusenteNome = professorAusenteNome; }
    public LocalDateTime getDataHoraAula() { return dataHoraAula; }
    public void setDataHoraAula(LocalDateTime dataHoraAula) { this.dataHoraAula = dataHoraAula; }
    public String getDescricaoAula() { return descricaoAula; }
    public void setDescricaoAula(String descricaoAula) { this.descricaoAula = descricaoAula; }
    public LocalDateTime getPrazo() { return prazo; }
    public void setPrazo(LocalDateTime prazo) { this.prazo = prazo; }
    public StatusConflitoAusencia getStatus() { return status; }
    public void setStatus(StatusConflitoAusencia status) { this.status = status; }
    public LocalDateTime getLembreteEnviadoEm() { return lembreteEnviadoEm; }
    public void setLembreteEnviadoEm(LocalDateTime lembreteEnviadoEm) { this.lembreteEnviadoEm = lembreteEnviadoEm; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
    public LocalDateTime getResolvidoEm() { return resolvidoEm; }
    public String getResolvidoPor() { return resolvidoPor; }
    public String getDesfecho() { return desfecho; }
}
