package io.github.slowq.core;

/**
 * 归一化引擎 SPI：输入一条原始 SQL，输出 {@link NormalizedSql}。
 *
 * <p>M1 只有词法实现 {@code io.github.slowq.core.lexer.LexerSqlNormalizer}；
 * M2 通过 SPI 接入 Druid AST 等更严谨的实现，且不触碰 core 其他代码。</p>
 */
public interface SqlNormalizer {

    /**
     * @param rawSql 原始 SQL（允许携带注释、多行、多余空白）
     * @param dbType 数据库方言名（如 {@code mysql}），未知方言由实现决定降级策略
     */
    NormalizedSql normalize(String rawSql, String dbType);
}