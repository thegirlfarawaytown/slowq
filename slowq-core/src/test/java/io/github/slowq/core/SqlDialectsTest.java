package io.github.slowq.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlDialectsTest {

    @Test
    void resolvesMySqlForVariants() {
        assertEquals("mysql", SqlDialects.resolve(null).name());
        assertEquals("mysql", SqlDialects.resolve("MYSQL").name());
        assertEquals("mysql", SqlDialects.resolve("mariadb").name());
    }

    @Test
    void unknownDialectFallsBackToMySql() {
        SqlDialect dialect = SqlDialects.resolve("unknown-db");
        assertNotNull(dialect);
        assertEquals("mysql", dialect.name());
        assertTrue(dialect.matches("mysql"));
        assertNotNull(dialect.normalizer(NormalizerConfig.defaults()));
    }

    @Test
    void normalizeDbTypeCanonicalizes() {
        assertEquals("mysql", SqlDialects.normalizeDbType(""));
        assertEquals("mysql", SqlDialects.normalizeDbType(null));
        assertEquals("mysql", SqlDialects.normalizeDbType(" MySQL "));
    }

    @Test
    void buildsNormalizer() {
        SqlNormalizer normalizer = SqlDialects.normalizer("mysql", NormalizerConfig.defaults());
        assertEquals("select ?", normalizer.normalize("SELECT 1", "mysql").getTemplate());
    }
}