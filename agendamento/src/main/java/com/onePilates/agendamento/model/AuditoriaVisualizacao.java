package com.onePilates.agendamento.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Registra quando um gestor abre o dashboard de outro usuário (NF-03). */
@Entity
@Table(name = "auditoria_visualizacao")
public class AuditoriaVisualizacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "visualizador_id")
    private Funcionario visualizador;

    /** PROFESSOR ou ALUNO. */
    @Column(name = "perfil_alvo", nullable = false, length = 20)
    private String perfilAlvo;

    @Column(name = "alvo_id", nullable = false)
    private Long alvoId;

    @Column(name = "visualizado_em", nullable = false)
    private LocalDateTime visualizadoEm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Funcionario getVisualizador() { return visualizador; }
    public void setVisualizador(Funcionario visualizador) { this.visualizador = visualizador; }
    public String getPerfilAlvo() { return perfilAlvo; }
    public void setPerfilAlvo(String perfilAlvo) { this.perfilAlvo = perfilAlvo; }
    public Long getAlvoId() { return alvoId; }
    public void setAlvoId(Long alvoId) { this.alvoId = alvoId; }
    public LocalDateTime getVisualizadoEm() { return visualizadoEm; }
    public void setVisualizadoEm(LocalDateTime visualizadoEm) { this.visualizadoEm = visualizadoEm; }
}
