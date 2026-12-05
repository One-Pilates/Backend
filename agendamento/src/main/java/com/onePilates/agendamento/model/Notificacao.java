package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.TipoDestinatario;
import com.onePilates.agendamento.model.enums.TipoNotificacao;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Aviso mostrado no sininho do app (e enviado como push quando o celular tem token registrado).
 * Guarda só o id da aula, sem chave estrangeira, porque a aula pode ser excluída depois.
 */
@Entity
@Table(name = "notificacao", indexes = @Index(name = "idx_notificacao_destinatario",
        columnList = "destinatario_tipo, destinatario_id, lida"))
public class Notificacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "destinatario_tipo", nullable = false, length = 20)
    private TipoDestinatario destinatarioTipo;

    @Column(name = "destinatario_id", nullable = false)
    private Long destinatarioId;

    @Enumerated(EnumType.STRING)
    // varchar e não enum do MySQL: assim um tipo novo não exige alterar a coluna
    @Column(nullable = false, length = 30, columnDefinition = "varchar(30)")
    private TipoNotificacao tipo;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 500)
    private String mensagem;

    private Long agendamentoId;

    @Column(nullable = false)
    private boolean lida;

    @Column(nullable = false)
    private LocalDateTime criadaEm;

    public Notificacao() {
    }

    public Notificacao(TipoDestinatario destinatarioTipo, Long destinatarioId, TipoNotificacao tipo,
                       String titulo, String mensagem, Long agendamentoId, LocalDateTime criadaEm) {
        this.destinatarioTipo = destinatarioTipo;
        this.destinatarioId = destinatarioId;
        this.tipo = tipo;
        this.titulo = titulo;
        this.mensagem = mensagem;
        this.agendamentoId = agendamentoId;
        this.criadaEm = criadaEm;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public TipoDestinatario getDestinatarioTipo() {
        return destinatarioTipo;
    }

    public Long getDestinatarioId() {
        return destinatarioId;
    }

    public TipoNotificacao getTipo() {
        return tipo;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getMensagem() {
        return mensagem;
    }

    public Long getAgendamentoId() {
        return agendamentoId;
    }

    public boolean isLida() {
        return lida;
    }

    public void setLida(boolean lida) {
        this.lida = lida;
    }

    public LocalDateTime getCriadaEm() {
        return criadaEm;
    }
}
