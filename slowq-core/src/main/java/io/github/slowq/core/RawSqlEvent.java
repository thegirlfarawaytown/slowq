package io.github.slowq.core;

/**
 * 输入适配层统一中间模型：把 MySQL 慢日志等各类输入压平为一条原始 SQL 事件。
 *
 * <p>字段名与规划文档 §3.2 保持一致；{@code queryTimeMs} 统一为毫秒，
 * {@code rowsExamined}/{@code rowsSent}/{@code timestamp} 取不到时为 0。</p>
 */
public final class RawSqlEvent {

    private final String rawSql;
    private final String dbType;
    private final long queryTimeMs;
    private final long rowsExamined;
    private final long rowsSent;
    private final long timestamp;

    private RawSqlEvent(Builder b) {
        this.rawSql = b.rawSql;
        this.dbType = b.dbType == null || b.dbType.trim().isEmpty() ? "mysql" : b.dbType;
        this.queryTimeMs = b.queryTimeMs;
        this.rowsExamined = b.rowsExamined;
        this.rowsSent = b.rowsSent;
        this.timestamp = b.timestamp;
    }

    public String getRawSql() {
        return rawSql;
    }

    public String getDbType() {
        return dbType;
    }

    public long getQueryTimeMs() {
        return queryTimeMs;
    }

    public long getRowsExamined() {
        return rowsExamined;
    }

    public long getRowsSent() {
        return rowsSent;
    }

    /** epoch 毫秒；无法解析时为 0。 */
    public long getTimestamp() {
        return timestamp;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String rawSql;
        private String dbType = "mysql";
        private long queryTimeMs;
        private long rowsExamined;
        private long rowsSent;
        private long timestamp;

        public Builder rawSql(String rawSql) {
            this.rawSql = rawSql;
            return this;
        }

        public Builder dbType(String dbType) {
            this.dbType = dbType;
            return this;
        }

        public Builder queryTimeMs(long queryTimeMs) {
            this.queryTimeMs = queryTimeMs;
            return this;
        }

        public Builder rowsExamined(long rowsExamined) {
            this.rowsExamined = rowsExamined;
            return this;
        }

        public Builder rowsSent(long rowsSent) {
            this.rowsSent = rowsSent;
            return this;
        }

        public Builder timestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public RawSqlEvent build() {
            return new RawSqlEvent(this);
        }
    }
}