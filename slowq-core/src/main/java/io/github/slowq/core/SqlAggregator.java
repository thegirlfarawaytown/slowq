package io.github.slowq.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聚合器：把 {@link RawSqlEvent} 归一化后按 fingerprint 聚合为 {@link SqlStat}。
 *
 * <p>M1 采用纯内存聚合；大日志的 {指纹数上限保护 / 采样 / 截断} 留到后续里程碑（规划 §8.3）。</p>
 */
public final class SqlAggregator {

    private final SqlNormalizer normalizer;
    private final Map<String, Accumulator> accs = new LinkedHashMap<>();

    public SqlAggregator(SqlNormalizer normalizer) {
        if (normalizer == null) {
            throw new IllegalArgumentException("normalizer must not be null");
        }
        this.normalizer = normalizer;
    }

    /**
     * 归一化并累积一条事件，返回该事件的 {@link NormalizedSql}（便于调用方记录 parseMode）。
     */
    public NormalizedSql add(RawSqlEvent event) {
        NormalizedSql ns = normalizer.normalize(event.getRawSql(), event.getDbType());
        Accumulator acc = accs.get(ns.getFingerprint());
        if (acc == null) {
            acc = new Accumulator(ns);
            accs.put(ns.getFingerprint(), acc);
        }
        acc.add(event);
        return ns;
    }

    /** 按 totalMs 降序（其次 count 降序）返回全部统计。 */
    public List<SqlStat> stats() {
        List<SqlStat> result = new ArrayList<>(accs.size());
        for (Accumulator acc : accs.values()) {
            result.add(acc.toStat());
        }
        Collections.sort(result, new Comparator<SqlStat>() {
            @Override
            public int compare(SqlStat a, SqlStat b) {
                int byTotal = Long.compare(b.getTotalMs(), a.getTotalMs());
                if (byTotal != 0) {
                    return byTotal;
                }
                return Long.compare(b.getCount(), a.getCount());
            }
        });
        return result;
    }

    public int size() {
        return accs.size();
    }

    private static final class Accumulator {
        private final NormalizedSql normalized;
        private long count;
        private long totalMs;
        private long minMs = Long.MAX_VALUE;
        private long maxMs;
        private long rowsExaminedSum;
        private final List<Long> times = new ArrayList<>();
        private String sampleRawSql;
        private long sampleTime = -1;
        private String dbType;

        Accumulator(NormalizedSql normalized) {
            this.normalized = normalized;
        }

        void add(RawSqlEvent e) {
            if (dbType == null) {
                dbType = e.getDbType();
            }
            long t = e.getQueryTimeMs();
            count++;
            totalMs += t;
            if (t < minMs) {
                minMs = t;
            }
            if (t > maxMs) {
                maxMs = t;
            }
            times.add(t);
            rowsExaminedSum += e.getRowsExamined();
            // 以耗时最长的一条作为"示例原 SQL"，最有代表性。
            if (sampleRawSql == null || t >= sampleTime) {
                sampleTime = t;
                sampleRawSql = e.getRawSql();
            }
        }

        SqlStat toStat() {
            List<Long> sorted = new ArrayList<>(times);
            Collections.sort(sorted);
            return new SqlStat(
                    normalized.getFingerprint(),
                    normalized.getTemplate(),
                    normalized.getParseMode(),
                    dbType,
                    count,
                    totalMs,
                    count == 0 ? 0d : (double) totalMs / count,
                    minMs == Long.MAX_VALUE ? 0L : minMs,
                    maxMs,
                    percentile(sorted, 0.50),
                    percentile(sorted, 0.95),
                    percentile(sorted, 0.99),
                    count == 0 ? 0d : (double) rowsExaminedSum / count,
                    sampleRawSql);
        }
    }

    /** 最近秩法（nearest-rank）分位数；空集返回 0。 */
    private static long percentile(List<Long> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0L;
        }
        int idx = (int) Math.ceil(p * sorted.size()) - 1;
        if (idx < 0) {
            idx = 0;
        }
        if (idx >= sorted.size()) {
            idx = sorted.size() - 1;
        }
        return sorted.get(idx);
    }
}