package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
    static final String CALL_DASHBOARD = "CALL dashboard_etl()";
    static final String CALL_ULTIMA_CARGA = "CALL etl_ultima_carga()";

    /** Rótulos com acento dos grupos do ETL; grupo novo sem rótulo aparece com a primeira letra maiúscula. */
    static final Map<String, String> ROTULOS_GRUPO = Map.of(
            "pilates", "Pilates",
            "fisioterapia", "Fisioterapia",
            "forca", "Força",
            "mobilidade", "Mobilidade");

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

    /** Executa dashboard_etl(), que devolve três result sets: KPIs, estudos por grupo e por ano. */
    public DashboardEtlDTO dashboard() {
        try {
            return jdbc().execute((Statement st) -> lerDashboard(st));
        } catch (DataAccessException ex) {
            log.error("[EVIDENCIAS] Falha ao chamar dashboard_etl: {}", ex.getMostSpecificCause().getMessage());
            throw indisponivel("dashboard_etl");
        }
    }

    static DashboardEtlDTO lerDashboard(Statement st) throws SQLException {
        boolean temResultado = st.execute(CALL_DASHBOARD);
        DashboardEtlDTO.Kpis kpis = null;
        List<DashboardEtlDTO.Grupo> grupos = new ArrayList<>();
        List<DashboardEtlDTO.Ano> anos = new ArrayList<>();
        int indice = 0;
        while (temResultado || st.getUpdateCount() != -1) {
            if (temResultado) {
                try (ResultSet rs = st.getResultSet()) {
                    if (indice == 0) {
                        if (rs.next()) {
                            kpis = lerKpis(rs);
                        }
                    } else if (indice == 1) {
                        while (rs.next()) {
                            String grupo = rs.getString("grupo");
                            grupos.add(new DashboardEtlDTO.Grupo(grupo, rotulo(grupo), rs.getLong("estudos")));
                        }
                    } else if (indice == 2) {
                        while (rs.next()) {
                            anos.add(new DashboardEtlDTO.Ano(rs.getInt("ano"), rs.getLong("estudos")));
                        }
                    }
                }
                indice++;
            }
            temResultado = st.getMoreResults();
        }
        return new DashboardEtlDTO(kpis, grupos, anos);
    }

    /** Id da última carga do ETL, ou null se a base nunca foi carregada. */
    public Long ultimaCarga() {
        try {
            List<Long> ids = jdbc().query(CALL_ULTIMA_CARGA, (rs, i) -> {
                long id = rs.getLong("carga_id");
                return rs.wasNull() ? null : id;
            });
            return ids.isEmpty() ? null : ids.get(0);
        } catch (DataAccessException ex) {
            log.error("[EVIDENCIAS] Falha ao chamar etl_ultima_carga: {}", ex.getMostSpecificCause().getMessage());
            throw indisponivel("etl_ultima_carga");
        }
    }

    static DashboardEtlDTO.Kpis lerKpis(ResultSet rs) throws SQLException {
        long estudos = rs.getLong("estudos");
        long referencias = rs.getLong("referencias");
        long comResumo = rs.getLong("referencias_com_resumo");
        long randomizados = rs.getLong("randomizados");
        long conhecida = rs.getLong("randomizacao_conhecida");
        long cargaLida = rs.getLong("carga_id");
        Long cargaId = rs.wasNull() ? null : cargaLida;
        Timestamp carregadoEm = rs.getTimestamp("carregado_em");
        return new DashboardEtlDTO.Kpis(estudos, referencias, percentual(comResumo, referencias),
                percentual(randomizados, conhecida),
                carregadoEm == null ? null : carregadoEm.toLocalDateTime(),
                rs.getString("snapshot"), cargaId);
    }

    static Double percentual(long parte, long total) {
        if (total <= 0) {
            return null;
        }
        return Math.round(parte * 1000.0 / total) / 10.0;
    }

    static String rotulo(String grupo) {
        if (grupo == null || grupo.isBlank()) {
            return "Outros";
        }
        String conhecido = ROTULOS_GRUPO.get(grupo);
        return conhecido != null ? conhecido : Character.toUpperCase(grupo.charAt(0)) + grupo.substring(1);
    }

    private static BusinessException indisponivel(String procedure) {
        return new BusinessException(
                "A base de evidências não está disponível agora. Verifique se a carga do ETL foi feita e se a "
                        + "conta do banco tem EXECUTE na procedure " + procedure + ".",
                "BASE_EVIDENCIAS_INDISPONIVEL");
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
