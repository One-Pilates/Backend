package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
import com.onePilates.agendamento.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.StatementCallback;

import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Leitura dos três result sets de dashboard_etl() e do id da última carga. */
class EstudosEtlRepositoryDashboardTest {

    private ResultSet kpis(boolean comCarga) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.next()).thenReturn(true, false);
        when(rs.getLong("estudos")).thenReturn(11182L);
        when(rs.getLong("referencias")).thenReturn(28978L);
        when(rs.getLong("referencias_com_resumo")).thenReturn(27919L);
        when(rs.getLong("randomizados")).thenReturn(8844L);
        when(rs.getLong("randomizacao_conhecida")).thenReturn(10468L);
        when(rs.getLong("carga_id")).thenReturn(comCarga ? 3L : 0L);
        when(rs.wasNull()).thenReturn(!comCarga);
        when(rs.getTimestamp("carregado_em"))
                .thenReturn(comCarga ? Timestamp.valueOf(LocalDateTime.of(2026, 12, 5, 6, 34)) : null);
        when(rs.getString("snapshot")).thenReturn(comCarga ? "20261205_export_ctgov.zip" : null);
        return rs;
    }

    private ResultSet grupos() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.next()).thenReturn(true, true, true, false);
        when(rs.getString("grupo")).thenReturn("forca", "pilates", "yoga");
        when(rs.getLong("estudos")).thenReturn(5483L, 325L, 12L);
        return rs;
    }

    private ResultSet anos() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.next()).thenReturn(true, false);
        when(rs.getInt("ano")).thenReturn(2024);
        when(rs.getLong("estudos")).thenReturn(1341L);
        return rs;
    }

    @Test
    void lerDashboard_percorreOsTresResultSets() throws Exception {
        Statement st = mock(Statement.class);
        ResultSet k = kpis(true);
        ResultSet g = grupos();
        ResultSet a = anos();
        when(st.execute(EstudosEtlRepository.CALL_DASHBOARD)).thenReturn(true);
        when(st.getResultSet()).thenReturn(k, g, a);
        // depois do 3º result set vem a contagem de atualização da própria CALL, e então o fim
        when(st.getMoreResults()).thenReturn(true, true, false, false);
        when(st.getUpdateCount()).thenReturn(0, -1);

        DashboardEtlDTO d = EstudosEtlRepository.lerDashboard(st);

        assertEquals(11182L, d.kpis().estudos());
        assertEquals(96.3, d.kpis().pctResumo());
        assertEquals(84.5, d.kpis().pctRandomizado());
        assertEquals(3L, d.kpis().cargaId());
        assertEquals(LocalDateTime.of(2026, 12, 5, 6, 34), d.kpis().atualizadoEm());
        assertEquals(List.of("Força", "Pilates", "Yoga"), d.grupos().stream().map(DashboardEtlDTO.Grupo::rotulo).toList());
        assertEquals(2024, d.anos().get(0).ano());
    }

    @Test
    void lerDashboard_semCargaDeixaDataEIdVazios() throws Exception {
        Statement st = mock(Statement.class);
        ResultSet k = kpis(false);
        ResultSet vazio = mock(ResultSet.class);
        when(st.execute(EstudosEtlRepository.CALL_DASHBOARD)).thenReturn(true);
        when(st.getResultSet()).thenReturn(k, vazio, vazio);
        when(st.getMoreResults()).thenReturn(true, true, false);
        when(st.getUpdateCount()).thenReturn(-1);

        DashboardEtlDTO d = EstudosEtlRepository.lerDashboard(st);

        assertNull(d.kpis().cargaId());
        assertNull(d.kpis().atualizadoEm());
        assertEquals(0, d.grupos().size());
    }

    @Test
    void lerDashboard_semLinhaDeKpis() throws Exception {
        Statement st = mock(Statement.class);
        ResultSet vazio = mock(ResultSet.class);
        when(st.execute(EstudosEtlRepository.CALL_DASHBOARD)).thenReturn(true);
        when(st.getResultSet()).thenReturn(vazio);
        when(st.getMoreResults()).thenReturn(false);
        when(st.getUpdateCount()).thenReturn(-1);

        assertNull(EstudosEtlRepository.lerDashboard(st).kpis());
    }

    @Test
    void percentualERotulo() {
        assertNull(EstudosEtlRepository.percentual(1, 0));
        assertEquals(50.0, EstudosEtlRepository.percentual(1, 2));
        assertEquals("Outros", EstudosEtlRepository.rotulo(null));
        assertEquals("Outros", EstudosEtlRepository.rotulo(" "));
        assertEquals("Mobilidade", EstudosEtlRepository.rotulo("mobilidade"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void dashboardEUltimaCarga_usamOJdbcTemplate() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DashboardEtlDTO esperado = new DashboardEtlDTO(null, List.of(), List.of());
        when(jdbc.execute(any(StatementCallback.class))).thenReturn(esperado);
        when(jdbc.query(eq(EstudosEtlRepository.CALL_ULTIMA_CARGA), any(RowMapper.class)))
                .thenReturn(List.of(7L))
                .thenReturn(List.of());
        EstudosEtlRepository repo = new EstudosEtlRepository(jdbc);

        assertEquals(esperado, repo.dashboard());
        assertEquals(7L, repo.ultimaCarga());
        assertNull(repo.ultimaCarga());
    }

    @Test
    @SuppressWarnings("unchecked")
    void falhaNoBancoViraBaseIndisponivel() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.execute(any(StatementCallback.class))).thenThrow(new DataAccessResourceFailureException("fora"));
        when(jdbc.query(anyString(), any(RowMapper.class))).thenThrow(new DataAccessResourceFailureException("fora"));
        EstudosEtlRepository repo = new EstudosEtlRepository(jdbc);

        assertThrows(BusinessException.class, repo::dashboard);
        assertThrows(BusinessException.class, repo::ultimaCarga);
    }
}
