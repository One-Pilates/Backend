package com.onePilates.agendamento.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Auditoria de cada pesquisa na base de evidências: quem pesquisou, o que foi enviado e o que voltou. */
@Entity
@Table(name = "pesquisa_evidencia")
public class PesquisaEvidencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id")
    private Funcionario usuario;

    @ManyToOne
    @JoinColumn(name = "aluno_id")
    private Aluno aluno;

    @Column(name = "texto_original", columnDefinition = "TEXT")
    private String textoOriginal;

    @Column(name = "termos_ingles", length = 200)
    private String termosIngles;

    private Integer idade;

    @Column(length = 200)
    private String grupos;

    private Integer limite;

    @Column(name = "quantidade_resultados")
    private Integer quantidadeResultados;

    /** Links devolvidos pela procedure, um por linha. */
    @Column(columnDefinition = "TEXT")
    private String links;

    @Column(length = 30)
    private String status;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    public PesquisaEvidencia() {
    }

    public Long getId() { return id; }
    public Funcionario getUsuario() { return usuario; }
    public void setUsuario(Funcionario usuario) { this.usuario = usuario; }
    public Aluno getAluno() { return aluno; }
    public void setAluno(Aluno aluno) { this.aluno = aluno; }
    public String getTextoOriginal() { return textoOriginal; }
    public void setTextoOriginal(String textoOriginal) { this.textoOriginal = textoOriginal; }
    public String getTermosIngles() { return termosIngles; }
    public void setTermosIngles(String termosIngles) { this.termosIngles = termosIngles; }
    public Integer getIdade() { return idade; }
    public void setIdade(Integer idade) { this.idade = idade; }
    public String getGrupos() { return grupos; }
    public void setGrupos(String grupos) { this.grupos = grupos; }
    public Integer getLimite() { return limite; }
    public void setLimite(Integer limite) { this.limite = limite; }
    public Integer getQuantidadeResultados() { return quantidadeResultados; }
    public void setQuantidadeResultados(Integer quantidadeResultados) { this.quantidadeResultados = quantidadeResultados; }
    public String getLinks() { return links; }
    public void setLinks(String links) { this.links = links; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
}
