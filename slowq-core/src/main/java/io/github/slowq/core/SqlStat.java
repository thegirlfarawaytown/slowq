package io.github.slowq.core;

/**
 * 按 fingerprint 聚合后的统计结果（一条"等价 SQL"的画像）。
 *
 * <p>耗时单位均为毫秒；{@code avgRowsExamined} 用于后续"rows_examined 大 && rows_sent 小
 * → 疑似全表扫描"的启发式提示（M3）。</p>
 */
public final class SqlStat {

    private final String fingerprint;
    private final String template;
    private final String parseMode;
    private final String dbType;
    private final long count;
    private final long totalMs;
    private final double avgMs;
    private final long minMs;
    private final long maxMs;
    private final long p50Ms;
    private final long p95Ms;
    private final long p99Ms;
    private final double avgRowsExamined;
    private final String sampleRawSql;

    SqlStat(String fingerprint, String template, String parseMode, String dbType,
            long count, long totalMs, double avgMs, long minMs, long maxMs,
            long p50Ms, long p95Ms, long p99Ms, double avgRowsExamined, String sampleRawSql) {
        this.fingerprint = fingerprint;
        this.template = template;
        this.parseMode = parseMode;
        this.dbType = dbType;
        this.count = count;
        this.totalMs = totalMs;
        this.avgMs = avgMs;
        this.minMs = minMs;
        this.maxMs = maxMs;
        this.p50Ms = p50Ms;
        this.p95Ms = p95Ms;
        this.p99Ms = p99Ms;
        this.avgRowsExamined = avgRowsExamined;
        this.sampleRawSql = sampleRawSql;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getTemplate() {
        return template;
    }

    public String getParseMode() {
        return parseMode;
    }

    public String getDbType() {
        return dbType;
    }

    public long getCount() {
        return count;
    }

    public long getTotalMs() {
        return totalMs;
    }

    public double getAvgMs() {
        return avgMs;
    }

    public long getMinMs() {
        return minMs;
    }

    public long getMaxMs() {
        return maxMs;
    }

    public long getP50Ms() {
        return p50Ms;
    }

    public long getP95Ms() {
        return p95Ms;
    }

    public long getP99Ms() {
        return p99Ms;
    }

    public double getAvgRowsExamined() {
        return avgRowsExamined;
    }

    public String getSampleRawSql() {
        return sampleRawSql;
    }
}