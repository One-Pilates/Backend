package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.OrigemDiagnostico;
import com.onePilates.agendamento.model.enums.RegiaoCorporal;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Diagnóstico ou condição de saúde de um aluno. Dado pessoal sensível (LGPD, art. 11):
 * só professores do aluno, secretaria e administração acessam, e nunca vai identificado para a IA.
 */
@Entity
@Table(name = "aluno_diagnostico")
public class AlunoDiagnostico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "aluno_id")
    private Aluno aluno;

    @Column(nullable = false, length = 200)
    private String condicao;

    @Enumerated(EnumType.STRING)
    @Column(name = "regiao_corporal", length = 30)
    private RegiaoCorporal regiaoCorporal;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private OrigemDiagnostico origem;

    @Column(nullable = false)
    private Boolean ativo = true;

    @Column(name = "data_registro", nullable = false)
    private LocalDateTime dataRegistro;

    @Column(name = "data_atualizacao")
    private LocalDateTime dataAtualizacao;

    @ManyToOne
    @JoinColumn(name = "registrado_por_id")
    private Funcionario registradoPor;

    public AlunoDiagnostico() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Aluno getAluno() { return aluno; }
    public void setAluno(Aluno aluno) { this.aluno = aluno; }
    public String getCondicao() { return condicao; }
    public void setCondicao(String condicao) { this.condicao = condicao; }
    public RegiaoCorporal getRegiaoCorporal() { return regiaoCorporal; }
    public void setRegiaoCorporal(RegiaoCorporal regiaoCorporal) { this.regiaoCorporal = regiaoCorporal; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public OrigemDiagnostico getOrigem() { return origem; }
    public void setOrigem(OrigemDiagnostico origem) { this.origem = origem; }
    public Boolean getAtivo() { return ativo; }
    public void setAtivo(Boolean ativo) { this.ativo = ativo; }
    public LocalDateTime getDataRegistro() { return dataRegistro; }
    public void setDataRegistro(LocalDateTime dataRegistro) { this.dataRegistro = dataRegistro; }
    public LocalDateTime getDataAtualizacao() { return dataAtualizacao; }
    public void setDataAtualizacao(LocalDateTime dataAtualizacao) { this.dataAtualizacao = dataAtualizacao; }
    public Funcionario getRegistradoPor() { return registradoPor; }
    public void setRegistradoPor(Funcionario registradoPor) { this.registradoPor = registradoPor; }
}
