package com.onePilates.agendamento.evidencia.dto;

/** Uma linha devolvida por buscar_estudos_para_aula. O índice começa em 1 e é usado pelas sugestões. */
public record EstudoEvidenciaDTO(
        int indice,
        String tituloEstudo,
        String tituloArtigo,
        String tipoReferencia,
        Integer ano,
        String resumo,
        String link
) {
    public String tituloExibicao() {
        return tituloArtigo != null && !tituloArtigo.isBlank() ? tituloArtigo : tituloEstudo;
    }
}
