package io.github.slowq.core;

import java.util.Locale;
import java.util.ServiceLoader;

/**
 * 方言注册表：按 dbType 解析 {@link SqlDialect}。
 *
 * <p>优先通过 SPI 发现实现；发现不到时回退为内置 {@link MySqlDialect}，
 * 保证 core 单独使用也永远可用。</p>
 */
public final class SqlDialects {

    private SqlDialects() {
    }

    /** 标准化 dbType；空值/空串归一为 {@code mysql}。 */
    public static String normalizeDbType(String dbType) {
        if (dbType == null || dbType.trim().isEmpty()) {
            return MySqlDialect.NAME;
        }
        return dbType.trim().toLowerCase(Locale.ROOT);
    }

    public static SqlDialect resolve(String dbType) {
        String d = normalizeDbType(dbType);
        for (SqlDialect dialect : ServiceLoader.load(SqlDialect.class)) {
            if (dialect.matches(d)) {
                return dialect;
            }
        }
        return new MySqlDialect();
    }

    public static SqlNormalizer normalizer(String dbType, NormalizerConfig config) {
        return resolve(dbType).normalizer(config);
    }
}