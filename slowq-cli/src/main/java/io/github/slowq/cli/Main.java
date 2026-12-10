package io.github.slowq.cli;

import io.github.slowq.core.NormalizerConfig;
import io.github.slowq.core.RawSqlEvent;
import io.github.slowq.core.SqlAggregator;
import io.github.slowq.core.SqlNormalizer;
import io.github.slowq.core.SqlStat;
import io.github.slowq.input.mysql.MysqlSlowLogParser;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * slowq 命令行入口（M1 手写参数解析，无 picocli 依赖）。
 *
 * <p>用法：{@code slowq analyze <慢日志文件> [--db mysql] [--top N] [--json]
 * [--parameterize-limit true|false]}</p>
 */
public final class Main {

    public static void main(String[] args) {
        int code = new Main().run(args, System.out, System.err);
        System.exit(code);
    }

    int run(String[] args, PrintStream out, PrintStream err) {
        Options opts;
        try {
            opts = Options.parse(args);
        } catch (HelpRequested h) {
            out.println(usage());
            return 0;
        } catch (UsageException e) {
            err.println("error: " + e.getMessage());
            err.println();
            err.println(usage());
            return 2;
        }

        NormalizerConfig config = NormalizerConfig.builder()
                .parameterizeLimit(opts.parameterizeLimit)
                .build();
        SqlNormalizer normalizer = io.github.slowq.core.SqlDialects.normalizer(opts.dbType, config);
        SqlAggregator aggregator = new SqlAggregator(normalizer);

        MysqlSlowLogParser parser = new MysqlSlowLogParser();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(opts.file), StandardCharsets.UTF_8))) {
            parser.parse(reader, new java.util.function.Consumer<RawSqlEvent>() {
                @Override
                public void accept(RawSqlEvent e) {
                    aggregator.add(e);
                }
            });
        } catch (IOException e) {
            err.println("error: cannot read file " + opts.file + ": " + e.getMessage());
            return 1;
        }

        List<SqlStat> all = aggregator.stats();
        List<SqlStat> topN = all.size() > opts.top ? all.subList(0, opts.top) : all;

        long totalQueries = 0;
        for (SqlStat s : all) {
            totalQueries += s.getCount();
        }
        String parseMode = topN.isEmpty() ? "lexer" : topN.get(0).getParseMode();
        ReportMeta meta = new ReportMeta(opts.file, opts.dbType, parseMode,
                opts.parameterizeLimit, totalQueries, all.size());

        out.print(opts.json ? ReportRenderer.renderJson(meta, topN) : ReportRenderer.renderText(meta, topN));
        return 0;
    }

    private static String usage() {
        return "Usage: slowq analyze <file> [options]\n"
                + "\n"
                + "Options:\n"
                + "  --db <mysql>                  database dialect (M1: only mysql)\n"
                + "  --top <N>                     show top N templates (default 10)\n"
                + "  --json                        output JSON instead of text\n"
                + "  --parameterize-limit <bool>   fold LIMIT/OFFSET numbers (default true)\n"
                + "  -h, --help                    show this help";
    }

    /** 解析后的命令行选项。 */
    static final class Options {
        String file;
        String dbType = "mysql";
        int top = 10;
        boolean json;
        boolean parameterizeLimit = true;

        static Options parse(String[] args) throws UsageException {
            Options o = new Options();
            List<String> positional = new ArrayList<>();
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                if ("analyze".equals(a)) {
                    continue;
                } else if ("--db".equals(a)) {
                    o.dbType = require(args, ++i, a);
                } else if ("--top".equals(a)) {
                    o.top = parseInt(require(args, ++i, a), a);
                } else if ("--json".equals(a)) {
                    o.json = true;
                } else if ("--format".equals(a)) {
                    o.json = "json".equalsIgnoreCase(require(args, ++i, a));
                } else if ("--parameterize-limit".equals(a)) {
                    o.parameterizeLimit = parseBool(require(args, ++i, a), a);
                } else if ("-h".equals(a) || "--help".equals(a)) {
                    throw new HelpRequested();
                } else if (a.startsWith("--")) {
                    throw new UsageException("unknown option: " + a);
                } else {
                    positional.add(a);
                }
            }
            if (!positional.isEmpty()) {
                o.file = positional.get(0);
            }
            if (o.file == null) {
                throw new UsageException("missing <file>");
            }
            if (o.top <= 0) {
                throw new UsageException("--top must be > 0");
            }
            return o;
        }

        private static String require(String[] args, int i, String opt) throws UsageException {
            if (i >= args.length) {
                throw new UsageException(opt + " requires a value");
            }
            return args[i];
        }

        private static int parseInt(String v, String opt) throws UsageException {
            try {
                return Integer.parseInt(v.trim());
            } catch (NumberFormatException e) {
                throw new UsageException(opt + " expects an integer, got: " + v);
            }
        }

        private static boolean parseBool(String v, String opt) throws UsageException {
            if ("true".equalsIgnoreCase(v.trim())) {
                return true;
            }
            if ("false".equalsIgnoreCase(v.trim())) {
                return false;
            }
            throw new UsageException(opt + " expects true|false, got: " + v);
        }
    }

    static class UsageException extends Exception {
        UsageException(String message) {
            super(message);
        }
    }

    static final class HelpRequested extends UsageException {
        HelpRequested() {
            super("help");
        }
    }
}