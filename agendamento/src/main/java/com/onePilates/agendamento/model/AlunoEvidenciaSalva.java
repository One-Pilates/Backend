package com.onePilates.agendamento.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Estudo da base de evidências que o professor guardou na ficha do aluno. */
@Entity
@Table(name = "aluno_evidencia_salva",
        uniqueConstraints = @UniqueConstraint(columnNames = {"aluno_id", "link"}))
public class AlunoEvidenciaSalva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "aluno_id")
    private Aluno aluno;

    @Column(nullable = false, length = 1000)
    private String titulo;

    @Column(nullable = false, length = 500)
    private String link;

    @Column(name = "tipo_referencia", length = 80)
    private String tipoReferencia;

    private Integer ano;

    @Column(columnDefinition = "TEXT")
    private String nota;

    @ManyToOne
    @JoinColumn(name = "salvo_por_id")
    private Funcionario salvoPor;

    @Column(name = "salvo_em", nullable = false)
    private LocalDateTime salvoEm;

    public AlunoEvidenciaSalva() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Aluno getAluno() { return aluno; }
    public void setAluno(Aluno aluno) { this.aluno = aluno; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }
    public String getTipoReferencia() { return tipoReferencia; }
    public void setTipoReferencia(String tipoReferencia) { this.tipoReferencia = tipoReferencia; }
    public Integer getAno() { return ano; }
    public void setAno(Integer ano) { this.ano = ano; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public Funcionario getSalvoPor() { return salvoPor; }
    public void setSalvoPor(Funcionario salvoPor) { this.salvoPor = salvoPor; }
    public LocalDateTime getSalvoEm() { return salvoEm; }
    public void setSalvoEm(LocalDateTime salvoEm) { this.salvoEm = salvoEm; }
}
