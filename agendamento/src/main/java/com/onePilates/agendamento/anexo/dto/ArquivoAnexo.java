package com.onePilates.agendamento.anexo.dto;

/** Conteúdo de um anexo pronto para ser devolvido no download. */
public record ArquivoAnexo(String nome, String tipo, byte[] conteudo) {

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof ArquivoAnexo outro
                && java.util.Arrays.equals(conteudo, outro.conteudo) && java.util.Objects.equals(nome, outro.nome) && java.util.Objects.equals(tipo, outro.tipo));
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hash(nome, tipo) + java.util.Arrays.hashCode(conteudo);
    }

    /** Não imprime os bytes do arquivo (podem ser dados de saúde), só o tamanho. */
    @Override
    public String toString() {
        return "ArquivoAnexo[nome=" + nome + ", tipo=" + tipo + ", conteudo=" + (conteudo == null ? 0 : conteudo.length) + " bytes]";
    }
}
