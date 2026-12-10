package io.github.slowq.input.mysql;

import io.github.slowq.core.RawSqlEvent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MySQL 慢查询日志流式解析器。
 *
 * <p>支持头 {@code # Query_time: x  Lock_time: y  Rows_sent: a  Rows_examined: b} 与其后的
 * SQL 正文（可跨多行、以 {@code ;} 结尾）。{@code # Time:} 时间戳做宽松解析，
 * 取不到的字段填 0，不因格式漂移而中断（规划 §8.4）。</p>
 *
 * <p>逐行读取、逐条回调，避免把整个日志文件一次性载入内存（规划 §8.3）。</p>
 */
public final class MysqlSlowLogParser {

    private static final Pattern QUERY_TIME = Pattern.compile("Query_time:\\s*([0-9.]+)");
    private static final Pattern ROWS_SENT = Pattern.compile("Rows_sent:\\s*(\\d+)");
    private static final Pattern ROWS_EXAMINED = Pattern.compile("Rows_examined:\\s*(\\d+)");
    private static final Pattern TIME_ISO = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})[T ](\\d{2}:\\d{2}:\\d{2})");
    private static final Pattern TIME_OLD = Pattern.compile(
            "(?<!\\d)(\\d{2})(\\d{2})(\\d{2})\\s+(\\d{1,2}:\\d{2}:\\d{2})");
    private static final Pattern ADMIN_SET = Pattern.compile("(?i)^SET\\s+");

    private final SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** 解析整个文本，返回全部事件（小文件/测试便利方法）。 */
    public List<RawSqlEvent> parse(String content) {
        List<RawSqlEvent> result = new ArrayList<>();
        if (content == null || content.isEmpty()) {
            return result;
        }
        parse(new java.io.StringReader(content), new Consumer<RawSqlEvent>() {
            @Override
            public void accept(RawSqlEvent e) {
                result.add(e);
            }
        });
        return result;
    }

    /** 流式解析：每解析出一条事件立即回调 {@code consumer}。 */
    public void parse(Reader reader, Consumer<RawSqlEvent> consumer) {
        BufferedReader br = reader instanceof BufferedReader
                ? (BufferedReader) reader
                : new BufferedReader(reader);
        Pending p = new Pending();
        StringBuilder sqlBuf = new StringBuilder();
        try {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty()) {
                    continue;
                }
                if (t.charAt(0) == '#') {
                    handleHeaderLine(t, p);
                    continue;
                }
                // SQL 正文行：保留换行以维持 -- / # 行注释语义
                if (sqlBuf.length() > 0) {
                    sqlBuf.append('\n');
                }
                sqlBuf.append(line);
                if (t.endsWith(";")) {
                    flush(sqlBuf.toString(), p, consumer);
                    sqlBuf.setLength(0);
                }
            }
            // 日志尾部缺失 ';' 的兜底
            if (sqlBuf.length() > 0) {
                flush(sqlBuf.toString(), p, consumer);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read slow log", e);
        }
    }

    private void handleHeaderLine(String line, Pending p) {
        Matcher m = QUERY_TIME.matcher(line);
        if (m.find()) {
            double seconds = Double.parseDouble(m.group(1));
            p.queryTimeMs = Math.round(seconds * 1000.0);
        }
        m = ROWS_SENT.matcher(line);
        if (m.find()) {
            p.rowsSent = Long.parseLong(m.group(1));
        }
        m = ROWS_EXAMINED.matcher(line);
        if (m.find()) {
            p.rowsExamined = Long.parseLong(m.group(1));
        }
        m = TIME_ISO.matcher(line);
        if (m.find()) {
            p.timestamp = parseTime(m.group(1) + " " + m.group(2));
            return;
        }
        m = TIME_OLD.matcher(line);
        if (m.find()) {
            int yy = Integer.parseInt(m.group(1));
            int year = 2000 + yy;
            String[] hms = m.group(4).split(":", 2);
            int hour = Integer.parseInt(hms[0]);
            String text = String.format(Locale.ROOT, "%04d-%s-%s %02d:%s",
                    year, m.group(2), m.group(3), hour, hms[1]);
            p.timestamp = parseTime(text);
        }
    }

    private long parseTime(String text) {
        try {
            Date d = isoFormat.parse(text);
            return d.getTime();
        } catch (ParseException e) {
            return 0L;
        }
    }

    private void flush(String sqlText, Pending p, Consumer<RawSqlEvent> consumer) {
        boolean emitted = false;
        for (String part : sqlText.split(";", -1)) {
            String s = part.trim();
            if (s.isEmpty() || ADMIN_SET.matcher(s).lookingAt()) {
                continue; // 跳过 SET timestamp=... 等管理语句
            }
            consumer.accept(RawSqlEvent.builder()
                    .rawSql(s)
                    .dbType("mysql")
                    .queryTimeMs(p.queryTimeMs)
                    .rowsExamined(p.rowsExamined)
                    .rowsSent(p.rowsSent)
                    .timestamp(p.timestamp)
                    .build());
            emitted = true;
        }
        if (emitted) {
            p.reset();
        }
    }

    /** 一条慢日志头携带的度量，随其后第一条真实 SQL 一起消费。 */
    private static final class Pending {
        long queryTimeMs;
        long rowsExamined;
        long rowsSent;
        long timestamp;

        void reset() {
            queryTimeMs = 0;
            rowsExamined = 0;
            rowsSent = 0;
            timestamp = 0;
        }
    }
}