package org.example.admin.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * JDBC 侧与 MySQL {@code information_schema} 打交道的轻量工具：判断列是否存在、按需执行补列 DDL。
 * <p>
 * 供 {@link org.example.admin.bootstrap.AdminSchemaBootstrap}、{@link org.example.admin.masterdata.AdminMasterDataService} 等复用，避免多处复制相同 SQL。
 */
public final class JdbcSchemaDdl {

    private JdbcSchemaDdl() {
    }

    /**
     * 当前库中指定表是否已存在该列（按 {@code database()} 与表名、列名精确匹配）。
     */
    public static boolean hasColumn(JdbcTemplate jdbcTemplate, String tableName, String columnName) {
        Long count = jdbcTemplate.queryForObject(
            "select count(*) from information_schema.columns where table_schema = database() and table_name = ? and column_name = ?",
            Long.class,
            tableName,
            columnName
        );
        return count != null && count > 0;
    }

    /**
     * 若列不存在则执行传入的 {@code ALTER TABLE ... ADD COLUMN ...}（或其它单条 DDL）。
     */
    public static void ensureColumn(JdbcTemplate jdbcTemplate, String tableName, String columnName, String ddlSql) {
        if (!hasColumn(jdbcTemplate, tableName, columnName)) {
            jdbcTemplate.execute(ddlSql);
        }
    }

    /**
     * 是否已存在指定外键约束名（当前库、子表名、约束名精确匹配）。
     */
    public static boolean hasForeignKey(JdbcTemplate jdbcTemplate, String tableName, String constraintName) {
        Long count = jdbcTemplate.queryForObject(
            "select count(*) from information_schema.table_constraints "
                + "where table_schema = database() and table_name = ? and constraint_name = ? and constraint_type = 'FOREIGN KEY'",
            Long.class,
            tableName,
            constraintName
        );
        return count != null && count > 0;
    }

    /**
     * 若外键约束不存在则执行 {@code ALTER TABLE ... ADD CONSTRAINT ... FOREIGN KEY ...}。
     */
    public static void ensureForeignKey(JdbcTemplate jdbcTemplate, String tableName, String constraintName, String ddlSql) {
        if (!hasForeignKey(jdbcTemplate, tableName, constraintName)) {
            jdbcTemplate.execute(ddlSql);
        }
    }
}
