package io.github.slowq.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SqlAggregatorTest {

    private RawSqlEvent evt(String sql, long ms) {
        return RawSqlEvent.builder().rawSql(sql).dbType("mysql").queryTimeMs(ms)
                .rowsExamined(100).rowsSent(10).build();
    }

    @Test
    void aggregatesPercentilesAndSortsByTotal() {
        SqlAggregator agg = new SqlAggregator(SqlDialects.normalizer("mysql", NormalizerConfig.defaults()));

        // 指纹 A：id = ?
        agg.add(evt("SELECT * FROM t WHERE id = 1", 100));
        agg.add(evt("SELECT * FROM t WHERE id = 2", 200));
        agg.add(evt("SELECT * FROM t WHERE id = 3", 300));
        agg.add(evt("SELECT * FROM t WHERE id = 4", 400));
        // 指纹 B：name = ?
        agg.add(evt("SELECT * FROM t WHERE name = 'a'", 1000));
        agg.add(evt("SELECT * FROM t WHERE name = 'b'", 2000));

        List<SqlStat> stats = agg.stats();
        assertEquals(2, stats.size());

        // 按 totalMs 降序：B(3000) 排前，A(1000) 排后
        SqlStat top = stats.get(0);
        assertEquals("select * from t where name = ?", top.getTemplate());
        assertEquals(2, top.getCount());
        assertEquals(3000, top.getTotalMs());
        assertEquals(1500.0, top.getAvgMs(), 1e-6);
        assertEquals("SELECT * FROM t WHERE name = 'b'", top.getSampleRawSql());
        assertEquals(100.0, top.getAvgRowsExamined(), 1e-6);

        SqlStat second = stats.get(1);
        assertEquals("select * from t where id = ?", second.getTemplate());
        assertEquals(4, second.getCount());
        assertEquals(1000, second.getTotalMs());
        assertEquals(250.0, second.getAvgMs(), 1e-6);
        assertEquals(100, second.getMinMs());
        assertEquals(400, second.getMaxMs());
        assertEquals(200, second.getP50Ms());
        assertEquals(400, second.getP95Ms());
        assertEquals(400, second.getP99Ms());
        assertEquals("SELECT * FROM t WHERE id = 4", second.getSampleRawSql());
        assertNotNull(second.getFingerprint());
    }

    @Test
    void singleEventPercentiles() {
        SqlAggregator agg = new SqlAggregator(SqlDialects.normalizer("mysql", NormalizerConfig.defaults()));
        agg.add(evt("SELECT 1", 123));
        SqlStat s = agg.stats().get(0);
        assertEquals(123, s.getP50Ms());
        assertEquals(123, s.getP95Ms());
        assertEquals(123, s.getP99Ms());
        assertEquals(123, s.getTotalMs());
    }
}