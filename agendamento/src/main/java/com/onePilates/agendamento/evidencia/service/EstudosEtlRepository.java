package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.exception.BusinessException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

/**
 * Acesso à base de evidências do ETL. A aplicação não lê as tabelas etl_*: só executa a procedure
 * buscar_estudos_para_aula, com parâmetros (sem SQL montado a partir do texto do usuário).
 *
 * Se app.etl.datasource.url estiver preenchido, usa uma conta própria (recomendado: só EXECUTE na procedure).
 * Senão, usa o DataSource principal da aplicação.
 */
@Repository
public class EstudosEtlRepository {

    private static final Logger log = LoggerFactory.getLogger(EstudosEtlRepository.class);
    static final String CALL_BUSCA = "CALL buscar_estudos_para_aula(?, ?, ?, ?)";

    private final DataSource dataSourcePrincipal;
    private final String url;
    private final String usuario;
    private final String senha;
    private volatile JdbcTemplate jdbcTemplate;
    private HikariDataSource dataSourceEtl;

    @org.springframework.beans.factory.annotation.Autowired
    public EstudosEtlRepository(DataSource dataSourcePrincipal,
                                @Value("${app.etl.datasource.url:}") String url,
                                @Value("${app.etl.datasource.username:}") String usuario,
                                @Value("${app.etl.datasource.password:}") String senha) {
        this.dataSourcePrincipal = dataSourcePrincipal;
        this.url = url;
        this.usuario = usuario;
        this.senha = senha;
    }

    /** Construtor para testes. */
    EstudosEtlRepository(JdbcTemplate jdbcTemplate) {
        this.dataSourcePrincipal = null;
        this.url = "";
        this.usuario = "";
        this.senha = "";
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<EstudoEvidenciaDTO> buscar(String tema, String gruposCsv, Integer idade, int limite) {
        try {
            List<EstudoEvidenciaDTO> linhas = new ArrayList<>();
            jdbc().query(CALL_BUSCA, rs -> {
                int anoLido = rs.getInt("ano");
                Integer ano = rs.wasNull() ? null : anoLido;
                linhas.add(new EstudoEvidenciaDTO(
                        linhas.size() + 1,
                        rs.getString("titulo_estudo"),
                        rs.getString("titulo_artigo"),
                        rs.getString("tipo_referencia"),
                        ano,
                        rs.getString("resumo"),
                        rs.getString("link")));
            }, tema, gruposCsv, idade, limite);
            return linhas;
        } catch (DataAccessException ex) {
            log.error("[EVIDENCIAS] Falha ao chamar buscar_estudos_para_aula: {}", ex.getMostSpecificCause().getMessage());
            throw new BusinessException(
                    "A base de evidências não está disponível agora. Verifique se a carga do ETL foi feita "
                            + "e se a conta do banco tem EXECUTE na procedure buscar_estudos_para_aula.",
                    "BASE_EVIDENCIAS_INDISPONIVEL");
        }
    }

    private JdbcTemplate jdbc() {
        JdbcTemplate atual = jdbcTemplate;
        if (atual != null) {
            return atual;
        }
        synchronized (this) {
            if (jdbcTemplate == null) {
                if (url != null && !url.isBlank()) {
                    HikariConfig config = new HikariConfig();
                    config.setJdbcUrl(url);
                    config.setUsername(usuario);
                    config.setPassword(senha);
                    config.setMaximumPoolSize(3);
                    config.setPoolName("etl-evidencias");
                    dataSourceEtl = new HikariDataSource(config);
                    jdbcTemplate = new JdbcTemplate(dataSourceEtl);
                    log.info("[EVIDENCIAS] Usando conta própria para a base de evidências");
                } else {
                    jdbcTemplate = new JdbcTemplate(dataSourcePrincipal);
                    log.warn("[EVIDENCIAS] app.etl.datasource.url vazio: usando a conta principal do banco. "
                            + "Em produção, prefira uma conta só com EXECUTE na procedure.");
                }
            }
            return jdbcTemplate;
        }
    }

    @PreDestroy
    void fechar() {
        if (dataSourceEtl != null) {
            dataSourceEtl.close();
        }
    }
}
