package com.onePilates.agendamento.notificacao.repository;

import com.onePilates.agendamento.model.Notificacao;
import com.onePilates.agendamento.model.enums.TipoDestinatario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {

    List<Notificacao> findTop50ByDestinatarioTipoAndDestinatarioIdOrderByIdDesc(TipoDestinatario tipo, Long id);

    long countByDestinatarioTipoAndDestinatarioIdAndLidaFalse(TipoDestinatario tipo, Long id);

    Optional<Notificacao> findByIdAndDestinatarioTipoAndDestinatarioId(Long id, TipoDestinatario tipo, Long destinatarioId);

    @Modifying
    @Query("update Notificacao n set n.lida = true where n.destinatarioTipo = :tipo "
            + "and n.destinatarioId = :id and n.lida = false")
    int marcarTodasComoLidas(@Param("tipo") TipoDestinatario tipo, @Param("id") Long id);
}
