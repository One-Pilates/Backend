package com.onePilates.agendamento.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Exame ou laudo anexado a um diagnóstico do aluno. Dado de saúde (LGPD, art. 11): o arquivo fica numa pasta
 * privada do servidor, fora de /api/imagens, e só sai pelo endpoint que confere o acesso ao aluno.
 */
@Entity
@Table(name = "anexo_diagnostico", indexes = {
        @Index(name = "idx_anexo_diagnostico", columnList = "diagnostico_id"),
        @Index(name = "idx_anexo_aluno", columnList = "aluno_id")})
public class AnexoDiagnostico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "aluno_id", nullable = false)
    private Long alunoId;

    @Column(name = "diagnostico_id", nullable = false)
    private Long diagnosticoId;

    @Column(name = "nome_original", nullable = false, length = 200)
    private String nomeOriginal;

    @Column(name = "tipo_conteudo", nullable = false, length = 100)
    private String tipoConteudo;

    @Column(nullable = false)
    private Long tamanho;

    /** Caminho relativo à pasta de anexos; nunca é enviado ao cliente. */
    @Column(nullable = false, length = 300)
    private String arquivo;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "criado_por", length = 150)
    private String criadoPor;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAlunoId() { return alunoId; }
    public void setAlunoId(Long alunoId) { this.alunoId = alunoId; }
    public Long getDiagnosticoId() { return diagnosticoId; }
    public void setDiagnosticoId(Long diagnosticoId) { this.diagnosticoId = diagnosticoId; }
    public String getNomeOriginal() { return nomeOriginal; }
    public void setNomeOriginal(String nomeOriginal) { this.nomeOriginal = nomeOriginal; }
    public String getTipoConteudo() { return tipoConteudo; }
    public void setTipoConteudo(String tipoConteudo) { this.tipoConteudo = tipoConteudo; }
    public Long getTamanho() { return tamanho; }
    public void setTamanho(Long tamanho) { this.tamanho = tamanho; }
    public String getArquivo() { return arquivo; }
    public void setArquivo(String arquivo) { this.arquivo = arquivo; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(LocalDateTime criadoEm) { this.criadoEm = criadoEm; }
    public String getCriadoPor() { return criadoPor; }
    public void setCriadoPor(String criadoPor) { this.criadoPor = criadoPor; }
}
