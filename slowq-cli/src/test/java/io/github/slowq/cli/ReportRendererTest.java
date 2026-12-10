package io.github.slowq.cli;

import io.github.slowq.core.NormalizerConfig;
import io.github.slowq.core.RawSqlEvent;
import io.github.slowq.core.SqlAggregator;
import io.github.slowq.core.SqlDialects;
import io.github.slowq.core.SqlStat;
import io.github.slowq.input.mysql.MysqlSlowLogParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportRendererTest {

    private List<SqlStat> stats(String log) {
        SqlAggregator agg = new SqlAggregator(SqlDialects.normalizer("mysql", NormalizerConfig.defaults()));
        for (RawSqlEvent e : new MysqlSlowLogParser().parse(log)) {
            agg.add(e);
        }
        return agg.stats();
    }

    private ReportMeta meta(long totalQueries, int unique) {
        return new ReportMeta("slow.log", "mysql", "lexer", true, totalQueries, unique);
    }

    @Test
    void rendersTextReport() {
        String log = "# Query_time: 1.5  Rows_sent: 1  Rows_examined: 100\n"
                + "SELECT * FROM t WHERE id = 1;\n"
                + "# Query_time: 2.0  Rows_sent: 1  Rows_examined: 100\n"
                + "SELECT * FROM t WHERE id = 2;\n";
        List<SqlStat> s = stats(log);

        String text = ReportRenderer.renderText(meta(2, s.size()), s);
        assertTrue(text.contains("select * from t where id = ?"), text);
        assertTrue(text.contains("Count"), text);
        assertTrue(text.contains("v1:"), text);
        assertTrue(text.contains("SELECT * FROM t WHERE id = 2"), text); // 示例 = 最慢那条
    }

    @Test
    void rendersJsonReport() {
        String log = "# Query_time: 0.3  Rows_sent: 0  Rows_examined: 5\n"
                + "SELECT name FROM t WHERE name = 'alice';\n";
        List<SqlStat> s = stats(log);

        String json = ReportRenderer.renderJson(meta(1, s.size()), s);
        assertTrue(json.contains("\"totalQueries\":1"), json);
        assertTrue(json.contains("\"template\":\"select name from t where name = ?\""), json);
        assertTrue(json.contains("\"fingerprint\":\"v1:"), json);
        // 归一化模板已脱敏（不含原值），示例原 SQL 按需求保留原文供人工排查
        assertTrue(json.contains("\"sample\":\"SELECT name FROM t WHERE name = 'alice'\""), json);
    }
}