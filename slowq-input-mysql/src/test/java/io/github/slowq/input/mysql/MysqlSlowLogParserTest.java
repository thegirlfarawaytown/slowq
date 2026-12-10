package io.github.slowq.input.mysql;

import io.github.slowq.core.RawSqlEvent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MysqlSlowLogParserTest {

    private final MysqlSlowLogParser parser = new MysqlSlowLogParser();

    @Test
    void parsesHeaderMetricsAndMultiLineSql() {
        String log = "# Time: 2024-01-01T00:00:01.000000+08:00\n"
                + "# User@Host: root[root] @ localhost []\n"
                + "# Query_time: 1.234000  Lock_time: 0.000123  Rows_sent: 10  Rows_examined: 100\n"
                + "SET timestamp=1704067201;\n"
                + "SELECT * FROM orders WHERE user_id = 1001;\n"
                + "\n"
                + "# Time: 2024-01-01T00:00:02.000000+08:00\n"
                + "# Query_time: 0.500000  Lock_time: 0.000100  Rows_sent: 1  Rows_examined: 20\n"
                + "SET timestamp=1704067202;\n"
                + "SELECT id, name FROM users\n"
                + "WHERE id = 2002;\n";

        List<RawSqlEvent> events = parser.parse(log);
        assertEquals(2, events.size());

        RawSqlEvent first = events.get(0);
        assertEquals(1234, first.getQueryTimeMs());
        assertEquals(10, first.getRowsSent());
        assertEquals(100, first.getRowsExamined());
        assertEquals("mysql", first.getDbType());
        assertEquals("SELECT * FROM orders WHERE user_id = 1001", first.getRawSql());
        assertTrue(first.getTimestamp() > 0, "timestamp 应被解析");

        RawSqlEvent second = events.get(1);
        assertEquals(500, second.getQueryTimeMs());
        assertEquals("SELECT id, name FROM users\nWHERE id = 2002", second.getRawSql());
    }

    @Test
    void skipsSetTimestampAndTrailingHeaderWithoutSql() {
        String log = "# Query_time: 0.9  Rows_sent: 1  Rows_examined: 2\n"
                + "SET timestamp=1;\n"
                + "# Query_time: 0.8  Rows_sent: 2  Rows_examined: 3\n";

        List<RawSqlEvent> events = parser.parse(log);
        assertEquals(0, events.size(), "只有头、无真实 SQL 时应不产出事件");
    }

    @Test
    void toleratesLogSlowExtraFields() {
        String log = "# Query_time: 2.000000  Lock_time: 0.0001  Rows_sent: 0  Rows_examined: 500\n"
                + "# Thread_id: 42  Schema: app  QC_hit: No\n"
                + "SET timestamp=2;\n"
                + "SELECT COUNT(*) FROM big_table WHERE flag = 'x';\n";

        List<RawSqlEvent> events = parser.parse(log);
        assertEquals(1, events.size());
        assertEquals(2000, events.get(0).getQueryTimeMs());
        assertEquals(500, events.get(0).getRowsExamined());
    }

    @Test
    void handlesOldTwoDigitTimeFormat() {
        String log = "# Time: 220101  0:00:01\n"
                + "# Query_time: 1  Rows_sent: 0  Rows_examined: 0\n"
                + "SELECT 1;\n";
        List<RawSqlEvent> events = parser.parse(log);
        assertEquals(1, events.size());
        assertTrue(events.get(0).getTimestamp() > 0);
    }
}