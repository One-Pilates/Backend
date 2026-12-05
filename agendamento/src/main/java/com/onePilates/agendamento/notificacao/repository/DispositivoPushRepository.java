package com.onePilates.agendamento.notificacao.repository;

import com.onePilates.agendamento.model.DispositivoPush;
import com.onePilates.agendamento.model.enums.TipoDestinatario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DispositivoPushRepository extends JpaRepository<DispositivoPush, Long> {

    Optional<DispositivoPush> findByToken(String token);

    List<DispositivoPush> findByDestinatarioTipoAndDestinatarioId(TipoDestinatario tipo, Long id);
}
