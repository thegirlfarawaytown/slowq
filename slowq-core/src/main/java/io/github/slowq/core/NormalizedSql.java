package io.github.slowq.core;

/**
 * 归一化结果：{@code template} 是给人类看的等价模板，{@code fingerprint} 是聚合主键。
 *
 * <p>{@code parseMode} 标记归一化所走的路径（M1 固定为 {@code "lexer"}），
 * M2 接入 Druid AST 后可能为 {@code "druid-ast"}，便于排查质量。</p>
 */
public final class NormalizedSql {

    private final String template;
    private final String fingerprint;
    private final String parseMode;

    public NormalizedSql(String template, String fingerprint, String parseMode) {
        this.template = template;
        this.fingerprint = fingerprint;
        this.parseMode = parseMode;
    }

    public String getTemplate() {
        return template;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getParseMode() {
        return parseMode;
    }
}