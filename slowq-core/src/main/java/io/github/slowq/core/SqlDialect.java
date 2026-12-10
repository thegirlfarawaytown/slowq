package io.github.slowq.core;

/**
 * SQL 方言 SPI：一个方言绑定其归一化实现，便于 M2 把 AST 归一化按方言接入。
 *
 * <p>M1 仅内置 {@link MySqlDialect}；实现类通过
 * {@code META-INF/services/io.github.slowq.core.SqlDialect} 注册即可被自动发现。</p>
 */
public interface SqlDialect {

    /** 方言名，如 {@code mysql}。 */
    String name();

    /** 该方言是否匹配给定的 dbType（大小写不敏感；null 视作 mysql）。 */
    boolean matches(String dbType);

    /** 以指定配置构建该方言的归一化器。 */
    SqlNormalizer normalizer(NormalizerConfig config);
}