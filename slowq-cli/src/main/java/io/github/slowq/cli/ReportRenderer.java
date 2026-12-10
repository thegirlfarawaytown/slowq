package io.github.slowq.cli;

import io.github.slowq.core.SqlStat;

import java.util.List;
import java.util.Locale;

/** 把聚合结果渲染为文本报告或 JSON。 */
final class ReportRenderer {

    private ReportRenderer() {
    }

    static String renderText(ReportMeta meta, List<SqlStat> stats) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== slowq · MySQL slow query TopN report ===\n");
        sb.append("File:              ").append(meta.file).append('\n');
        sb.append("Dialect:           ").append(meta.dbType).append('\n');
        sb.append("Parse mode:        ").append(meta.parseMode).append('\n');
        sb.append("Parameterize LIMIT:").append(meta.parameterizeLimit).append('\n');
        sb.append("Total queries:     ").append(meta.totalQueries).append('\n');
        sb.append("Unique templates:  ").append(meta.uniqueTemplates).append('\n');
        sb.append('\n');

        if (stats.isEmpty()) {
            sb.append("(no slow SQL found)\n");
            return sb.toString();
        }

        sb.append(String.format(Locale.ROOT,
                "%-5s %-6s %-11s %-9s %-8s %-8s %-6s %-6s %-6s %-9s %s%n",
                "Rank", "Count", "Total(ms)", "Avg(ms)", "Min(ms)", "Max(ms)", "P50", "P95", "P99",
                "AvgRowsEx", "Template"));
        int rank = 0;
        for (SqlStat s : stats) {
            rank++;
            sb.append(String.format(Locale.ROOT,
                    "%-5d %-6d %-11d %-9.1f %-8d %-8d %-6d %-6d %-6d %-9.1f %s%n",
                    rank, s.getCount(), s.getTotalMs(), s.getAvgMs(), s.getMinMs(), s.getMaxMs(),
                    s.getP50Ms(), s.getP95Ms(), s.getP99Ms(), s.getAvgRowsExamined(),
                    s.getTemplate()));
            sb.append("       # ").append(s.getFingerprint()).append('\n');
            sb.append("       e.g. ").append(s.getSampleRawSql()).append('\n');
        }
        return sb.toString();
    }

    static String renderJson(ReportMeta meta, List<SqlStat> stats) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        sb.append("\"file\":").append(Json.quote(meta.file));
        sb.append(",\"dbType\":").append(Json.quote(meta.dbType));
        sb.append(",\"parseMode\":").append(Json.quote(meta.parseMode));
        sb.append(",\"parameterizeLimit\":").append(meta.parameterizeLimit);
        sb.append(",\"totalQueries\":").append(Json.num(meta.totalQueries));
        sb.append(",\"uniqueTemplates\":").append(Json.num(meta.uniqueTemplates));
        sb.append(",\"stats\":[");
        for (int i = 0; i < stats.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            SqlStat s = stats.get(i);
            sb.append('{');
            sb.append("\"fingerprint\":").append(Json.quote(s.getFingerprint()));
            sb.append(",\"template\":").append(Json.quote(s.getTemplate()));
            sb.append(",\"count\":").append(Json.num(s.getCount()));
            sb.append(",\"totalMs\":").append(Json.num(s.getTotalMs()));
            sb.append(",\"avgMs\":").append(Json.num(s.getAvgMs()));
            sb.append(",\"minMs\":").append(Json.num(s.getMinMs()));
            sb.append(",\"maxMs\":").append(Json.num(s.getMaxMs()));
            sb.append(",\"p50Ms\":").append(Json.num(s.getP50Ms()));
            sb.append(",\"p95Ms\":").append(Json.num(s.getP95Ms()));
            sb.append(",\"p99Ms\":").append(Json.num(s.getP99Ms()));
            sb.append(",\"avgRowsExamined\":").append(Json.num(s.getAvgRowsExamined()));
            sb.append(",\"sample\":").append(Json.quote(s.getSampleRawSql()));
            sb.append('}');
        }
        sb.append("]}");
        return sb.toString();
    }
}