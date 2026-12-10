package io.github.slowq.cli;

/** 报告元信息。 */
final class ReportMeta {
    final String file;
    final String dbType;
    final String parseMode;
    final boolean parameterizeLimit;
    final long totalQueries;
    final int uniqueTemplates;

    ReportMeta(String file, String dbType, String parseMode, boolean parameterizeLimit,
               long totalQueries, int uniqueTemplates) {
        this.file = file;
        this.dbType = dbType;
        this.parseMode = parseMode;
        this.parameterizeLimit = parameterizeLimit;
        this.totalQueries = totalQueries;
        this.uniqueTemplates = uniqueTemplates;
    }
}