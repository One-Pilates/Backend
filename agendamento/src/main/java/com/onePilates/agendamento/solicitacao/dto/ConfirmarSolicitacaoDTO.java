package com.onePilates.agendamento.solicitacao.dto;

/** Ambos opcionais: sem eles vale a sugestão (o professor pedido, se estiver livre, e a maior sala livre). */
public record ConfirmarSolicitacaoDTO(Long professorId, Long salaId) {
}
