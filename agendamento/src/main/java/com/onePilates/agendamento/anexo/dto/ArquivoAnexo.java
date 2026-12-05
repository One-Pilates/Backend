package com.onePilates.agendamento.anexo.dto;

/** Conteúdo de um anexo pronto para ser devolvido no download. */
public record ArquivoAnexo(String nome, String tipo, byte[] conteudo) {
}
