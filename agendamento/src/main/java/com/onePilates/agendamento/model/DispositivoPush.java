package com.onePilates.agendamento.model;

import com.onePilates.agendamento.model.enums.TipoDestinatario;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Token Expo Push de um celular. Um usuário pode ter vários aparelhos; um token pertence a um usuário. */
@Entity
@Table(name = "dispositivo_push")
public class DispositivoPush {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 200)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(name = "destinatario_tipo", nullable = false, length = 20)
    private TipoDestinatario destinatarioTipo;

    @Column(name = "destinatario_id", nullable = false)
    private Long destinatarioId;

    private LocalDateTime atualizadoEm;

    public DispositivoPush() {
    }

    public DispositivoPush(String token) {
        this.token = token;
    }

    public Long getId() {
        return id;
    }

    public String getToken() {
        return token;
    }

    public TipoDestinatario getDestinatarioTipo() {
        return destinatarioTipo;
    }

    public Long getDestinatarioId() {
        return destinatarioId;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void vincular(TipoDestinatario tipo, Long id, LocalDateTime agora) {
        this.destinatarioTipo = tipo;
        this.destinatarioId = id;
        this.atualizadoEm = agora;
    }
}
