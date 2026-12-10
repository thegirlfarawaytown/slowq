package io.github.slowq.core;

import io.github.slowq.core.lexer.LexerSqlNormalizer;

/**
 * MySQL 方言实现。
 *
 * <p>词法语义说明（对齐规划 §3.3）：反引号 `` ` `` = 标识符（保留）；
 * 双引号 {@code "} 按字符串字面量处理（MySQL 默认关闭 ANSI_QUOTES）；
 * 单引号字符串内既支持 {@code ''} 也支持 {@code \'} 转义。</p>
 */
public final class MySqlDialect implements SqlDialect {

    public static final String NAME = "mysql";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean matches(String dbType) {
        String d = dbType == null ? "" : dbType.trim().toLowerCase(java.util.Locale.ROOT);
        return d.isEmpty() || NAME.equals(d) || "mariadb".equals(d);
    }

    @Override
    public SqlNormalizer normalizer(NormalizerConfig config) {
        return new LexerSqlNormalizer(config == null ? NormalizerConfig.defaults() : config);
    }
}