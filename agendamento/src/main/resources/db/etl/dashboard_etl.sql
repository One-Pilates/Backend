-- Dashboard da base de evidências (NF-02).
-- Rode uma vez no banco onde o ETL carrega as tabelas etl_* (o ETL não recria estas procedures).
-- A conta da aplicação só precisa de EXECUTE nelas; quem cria (DEFINER) precisa de SELECT nas etl_*.
--
--   GRANT EXECUTE ON PROCEDURE onepilates.dashboard_etl TO '<conta_da_aplicacao>'@'%';
--   GRANT EXECUTE ON PROCEDURE onepilates.etl_ultima_carga TO '<conta_da_aplicacao>'@'%';

DROP PROCEDURE IF EXISTS dashboard_etl;
DROP PROCEDURE IF EXISTS etl_ultima_carga;

DELIMITER $$

-- Três result sets: (1) uma linha de KPIs, (2) estudos por grupo, (3) estudos por ano de conclusão.
CREATE PROCEDURE dashboard_etl()
    READS SQL DATA
    SQL SECURITY DEFINER
BEGIN
    SELECT
        (SELECT COUNT(*) FROM etl_estudo)                                          AS estudos,
        (SELECT COUNT(*) FROM etl_referencia)                                      AS referencias,
        (SELECT COUNT(*) FROM etl_referencia WHERE busca_status = 'ok')            AS referencias_com_resumo,
        (SELECT COUNT(*) FROM etl_estudo WHERE randomizado = 1)                    AS randomizados,
        (SELECT COUNT(*) FROM etl_estudo WHERE randomizado IS NOT NULL)            AS randomizacao_conhecida,
        c.id                                                                       AS carga_id,
        c.carregado_em                                                             AS carregado_em,
        c.snapshot                                                                 AS snapshot
    FROM (SELECT 1) AS um
    LEFT JOIN (SELECT id, carregado_em, snapshot FROM etl_carga ORDER BY id DESC LIMIT 1) AS c ON TRUE;

    SELECT grupo, COUNT(DISTINCT nct_id) AS estudos
    FROM etl_estudo_grupo
    GROUP BY grupo
    ORDER BY estudos DESC, grupo;

    SELECT YEAR(completion_date) AS ano, COUNT(*) AS estudos
    FROM etl_estudo
    WHERE completion_date IS NOT NULL
      AND completion_date <= CURRENT_DATE()
      AND YEAR(completion_date) >= YEAR(CURRENT_DATE()) - 14
    GROUP BY YEAR(completion_date)
    ORDER BY ano;
END$$

-- Só o id da última carga: usado para invalidar o cache do dashboard sem refazer as contagens.
CREATE PROCEDURE etl_ultima_carga()
    READS SQL DATA
    SQL SECURITY DEFINER
BEGIN
    SELECT MAX(id) AS carga_id FROM etl_carga;
END$$

DELIMITER ;
