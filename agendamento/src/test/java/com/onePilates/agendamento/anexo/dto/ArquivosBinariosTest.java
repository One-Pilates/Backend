package com.onePilates.agendamento.anexo.dto;

import com.onePilates.agendamento.imagem.service.ImagemService.DownloadImagem;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Records com byte[]: igualdade pelo conteúdo do array e toString sem os bytes. */
class ArquivosBinariosTest {

    @Test
    void arquivoAnexoComparaOConteudoENaoImprimeOsBytes() {
        ArquivoAnexo a = new ArquivoAnexo("laudo.pdf", "application/pdf", new byte[]{1, 2, 3});
        ArquivoAnexo b = new ArquivoAnexo("laudo.pdf", "application/pdf", new byte[]{1, 2, 3});
        ArquivoAnexo c = new ArquivoAnexo("laudo.pdf", "application/pdf", new byte[]{9});

        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b).isNotEqualTo(c).isNotEqualTo("outro");
        assertThat(a.toString()).contains("laudo.pdf", "3 bytes").doesNotContain("[B@");
        assertThat(new ArquivoAnexo("x", "y", null).toString()).contains("0 bytes");
    }

    @Test
    void downloadImagemComparaOConteudoENaoImprimeOsBytes() {
        DownloadImagem a = new DownloadImagem(new byte[]{4, 5}, "image/png");
        DownloadImagem b = new DownloadImagem(new byte[]{4, 5}, "image/png");
        DownloadImagem c = new DownloadImagem(new byte[]{4, 5}, "image/jpeg");

        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b).isNotEqualTo(c).isNotEqualTo(null);
        assertThat(a.toString()).contains("image/png", "2 bytes");
        assertThat(new DownloadImagem(null, "image/png").toString()).contains("0 bytes");
    }
}
