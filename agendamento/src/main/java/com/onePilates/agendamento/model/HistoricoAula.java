package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Quem trocou o professor, cancelou ou mexeu numa aula, quando e por quê. Sem chave estrangeira: sobrevive à exclusão da aula. */
@Entity
@Table(name = "historico_aula", indexes = @Index(name = "idx_historico_agendamento", columnList = "agendamento_id"))
public class HistoricoAula {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agendamento_id", nullable = false)
    private Long agendamentoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, columnDefinition = "varchar(30)")
    private AcaoHistoricoAula acao;

    @Column(nullable = false, length = 120)
    private String autor;

    @Column(nullable = false, length = 500)
    private String detalhe;

    @Column(nullable = false)
    private LocalDateTime registradoEm;

    public HistoricoAula() {
    }

    public HistoricoAula(Long agendamentoId, AcaoHistoricoAula acao, String autor, String detalhe, LocalDateTime agora) {
        this.agendamentoId = agendamentoId;
        this.acao = acao;
        this.autor = autor == null || autor.isBlank() ? "Sistema" : (autor.length() > 120 ? autor.substring(0, 120) : autor);
        this.detalhe = detalhe.length() > 500 ? detalhe.substring(0, 500) : detalhe;
        this.registradoEm = agora;
    }

    public Long getId() { return id; }
    public Long getAgendamentoId() { return agendamentoId; }
    public AcaoHistoricoAula getAcao() { return acao; }
    public String getAutor() { return autor; }
    public String getDetalhe() { return detalhe; }
    public LocalDateTime getRegistradoEm() { return registradoEm; }
}
