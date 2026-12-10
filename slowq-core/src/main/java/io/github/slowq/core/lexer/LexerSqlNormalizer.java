package io.github.slowq.core.lexer;

import io.github.slowq.core.Fingerprint;
import io.github.slowq.core.NormalizedSql;
import io.github.slowq.core.NormalizerConfig;
import io.github.slowq.core.SqlNormalizer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 词法归一化引擎（L2 层）：tokenize → 重写 → 渲染。
 *
 * <ol>
 *   <li>剥离注释、字符串/数字字面量替换为 {@code ?}；</li>
 *   <li>{@code IN (1,2,3)} 折叠为 {@code IN (?)}；{@code LIMIT/OFFSET} 按配置参数化；</li>
 *   <li>空白规范化 + 关键字小写（小关键字集），标识符/运算符/反引号标识符保留；</li>
 *   <li>生成 {@code template} 与 {@code v1:} 前缀 fingerprint，{@code parseMode="lexer"}。</li>
 * </ol>
 */
public final class LexerSqlNormalizer implements SqlNormalizer {

    /** 布尔/空值字面量：值位置折叠为 ?，紧跟在 IS/IS NOT 后则保留为关键字。 */
    private static final Set<String> BOOLEAN_LITERALS = setOf("null", "true", "false", "unknown");

    /** 其后期望一个"操作数"的关键字（用于判定一元 +/- 符号）。 */
    private static final Set<String> OPERAND_KEYWORDS = setOf(
            "select", "where", "and", "or", "not", "in", "then", "else", "when",
            "by", "set", "values", "between", "like", "having", "on", "limit", "offset");

    /** 需要小写的关键字集合（小集合，标识符保留原样以严格对齐规划约定）。 */
    private static final Set<String> KEYWORDS = setOf(
            "select", "from", "where", "group", "by", "having", "order", "limit", "offset",
            "insert", "into", "values", "update", "set", "delete", "replace", "call",
            "create", "alter", "drop", "truncate", "rename", "table", "index", "view", "trigger",
            "union", "all", "distinct", "as", "on", "using", "use", "force", "ignore", "straight_join",
            "join", "inner", "left", "right", "full", "cross", "outer", "natural",
            "and", "or", "not", "in", "is", "null", "like", "between", "exists",
            "case", "when", "then", "else", "end", "asc", "desc",
            "if", "with", "for", "lock", "share", "mode",
            "explain", "analyze", "show", "describe", "dual",
            "true", "false", "unknown",
            "primary", "key", "foreign", "references", "constraint", "unique", "check", "default",
            "collate", "charset", "engine", "comment", "partition");

    private final NormalizerConfig config;

    public LexerSqlNormalizer(NormalizerConfig config) {
        this.config = config == null ? NormalizerConfig.defaults() : config;
    }

    @Override
    public NormalizedSql normalize(String rawSql, String dbType) {
        List<Token> tokens = SqlLexer.tokenize(rawSql);
        List<Node> nodes = rewrite(tokens);
        String template = render(nodes);
        return new NormalizedSql(template, Fingerprint.of(template), "lexer");
    }

    // ---------------------------------------------------------------- rewrite

    private List<Node> rewrite(List<Token> tokens) {
        List<Node> out = new ArrayList<>();
        boolean expectingIs = false;
        int i = 0;
        int n = tokens.size();
        while (i < n) {
            Token t = tokens.get(i);
            switch (t.type) {
                case STRING:
                case NUMBER:
                    out.add(new Node(Kind.PLACEHOLDER, "?"));
                    expectingIs = false;
                    i++;
                    break;
                case QUOTED_IDENT:
                    out.add(new Node(Kind.QUOTED_IDENT, t.text));
                    expectingIs = false;
                    i++;
                    break;
                case SYMBOL:
                    if (("+".equals(t.text) || "-".equals(t.text)) && isUnarySign(tokens, i, out)) {
                        i++; // 一元符号并入后续字面量，字面量本身会变成 ?
                    } else {
                        out.add(new Node(Kind.SYMBOL, t.text));
                        i++;
                    }
                    expectingIs = false;
                    break;
                case WORD:
                default: {
                    String low = t.text.toLowerCase(Locale.ROOT);
                    if (config.collapseInLists() && "in".equals(low)) {
                        Integer after = tryFoldInList(tokens, i);
                        if (after != null) {
                            out.add(new Node(Kind.KEYWORD, "in"));
                            out.add(new Node(Kind.SYMBOL, "("));
                            out.add(new Node(Kind.PLACEHOLDER, "?"));
                            out.add(new Node(Kind.SYMBOL, ")"));
                            i = after;
                            expectingIs = false;
                            break;
                        }
                    }
                    if ("limit".equals(low)) {
                        i = emitLimit(tokens, i, out);
                        expectingIs = false;
                        break;
                    }
                    if (KEYWORDS.contains(low)) {
                        if ("is".equals(low)) {
                            out.add(new Node(Kind.KEYWORD, "is"));
                            expectingIs = true;
                        } else if ("not".equals(low)) {
                            out.add(new Node(Kind.KEYWORD, "not"));
                            // 不重置 expectingIs，以支持 IS NOT NULL 序列
                        } else if (BOOLEAN_LITERALS.contains(low)) {
                            if (expectingIs) {
                                out.add(new Node(Kind.KEYWORD, low));
                            } else {
                                out.add(new Node(Kind.PLACEHOLDER, "?"));
                            }
                            expectingIs = false;
                        } else {
                            out.add(new Node(Kind.KEYWORD, low));
                            expectingIs = false;
                        }
                    } else {
                        out.add(new Node(Kind.WORD, t.text));
                        expectingIs = false;
                    }
                    i++;
                    break;
                }
            }
        }
        return out;
    }

    /**
     * 尝试折叠 {@code IN (...)} 字面量列表。仅当括号内全部为字面量
     * （字符串/数字/占位符/布尔字面量）且用逗号分隔时才折叠，避免误伤子查询或表达式。
     *
     * @return 折叠后应继续处理的 token 下标（指向 {@code )} 之后）；不折叠返回 null。
     */
    private Integer tryFoldInList(List<Token> ts, int i) {
        int n = ts.size();
        if (i + 1 >= n || ts.get(i + 1).type != Token.Type.SYMBOL || !"(".equals(ts.get(i + 1).text)) {
            return null;
        }
        int j = i + 2;
        int depth = 1;
        int literalCount = 0;
        while (j < n && depth > 0) {
            Token t = ts.get(j);
            switch (t.type) {
                case STRING:
                case NUMBER:
                    literalCount++;
                    break;
                case WORD:
                    if (BOOLEAN_LITERALS.contains(t.text.toLowerCase(Locale.ROOT))) {
                        literalCount++;
                    } else {
                        return null;
                    }
                    break;
                case SYMBOL:
                    if ("?".equals(t.text)) {
                        literalCount++;
                    } else if ("(".equals(t.text)) {
                        depth++;
                    } else if (")".equals(t.text)) {
                        depth--;
                        if (depth == 0) {
                            break;
                        }
                    } else {
                        // 逗号合法继续；其它运算符（如算式、BETWEEN）视为不可折叠
                        if (!",".equals(t.text)) {
                            return null;
                        }
                    }
                    break;
                default:
                    return null;
            }
            j++;
        }
        if (depth != 0 || literalCount == 0) {
            return null;
        }
        return j; // 指向 ')' 之后
    }

    /** 处理 {@code LIMIT n} / {@code LIMIT n, m} / {@code LIMIT n OFFSET m}。 */
    private int emitLimit(List<Token> ts, int i, List<Node> out) {
        out.add(new Node(Kind.KEYWORD, "limit"));
        int n = ts.size();
        int j = i + 1;
        if (j < n && ts.get(j).type == Token.Type.NUMBER) {
            out.add(limitValueNode(ts.get(j)));
            j++;
        }
        if (j < n && ts.get(j).type == Token.Type.SYMBOL && ",".equals(ts.get(j).text)) {
            out.add(new Node(Kind.SYMBOL, ","));
            j++;
            if (j < n && ts.get(j).type == Token.Type.NUMBER) {
                out.add(limitValueNode(ts.get(j)));
                j++;
            }
        } else if (j < n && ts.get(j).type == Token.Type.WORD
                && "offset".equalsIgnoreCase(ts.get(j).text)) {
            out.add(new Node(Kind.KEYWORD, "offset"));
            j++;
            if (j < n && ts.get(j).type == Token.Type.NUMBER) {
                out.add(limitValueNode(ts.get(j)));
                j++;
            }
        }
        return j;
    }

    private Node limitValueNode(Token t) {
        if (config.parameterizeLimit()) {
            return new Node(Kind.PLACEHOLDER, "?");
        }
        return new Node(Kind.NUMBER, t.text);
    }

    /** 判断 {@code +}/{@code -} 是否为一元符号（其后是字面量且前一 token 期望操作数）。 */
    private boolean isUnarySign(List<Token> ts, int i, List<Node> out) {
        if (i + 1 >= ts.size()) {
            return false;
        }
        Token next = ts.get(i + 1);
        if (next.type != Token.Type.NUMBER && next.type != Token.Type.STRING) {
            return false;
        }
        if (out.isEmpty()) {
            return true;
        }
        Node prev = out.get(out.size() - 1);
        if (prev.kind == Kind.SYMBOL) {
            return !")".equals(prev.text);
        }
        if (prev.kind == Kind.KEYWORD) {
            return OPERAND_KEYWORDS.contains(prev.text);
        }
        return false;
    }

    // ---------------------------------------------------------------- render

    private String render(List<Node> nodes) {
        StringBuilder sb = new StringBuilder();
        Node prev = null;
        for (Node cur : nodes) {
            if (prev != null && needsSpace(prev, cur)) {
                sb.append(' ');
            }
            sb.append(cur.text);
            prev = cur;
        }
        return sb.toString();
    }

    private boolean needsSpace(Node prev, Node cur) {
        String a = prev.text;
        String b = cur.text;
        if (")".equals(b) || ",".equals(b) || ";".equals(b) || ".".equals(b)) {
            return false;
        }
        if ("(".equals(a) || ".".equals(a)) {
            return false;
        }
        if ("(".equals(b)) {
            // 标识符后紧跟 '('，视为函数调用 count(*)；关键字后需空格，如 IN ( / VALUES (。
            return !(prev.kind == Kind.WORD || prev.kind == Kind.QUOTED_IDENT);
        }
        return true;
    }

    // ---------------------------------------------------------------- inner

    private enum Kind { WORD, KEYWORD, QUOTED_IDENT, SYMBOL, PLACEHOLDER, NUMBER }

    private static final class Node {
        final Kind kind;
        final String text;

        Node(Kind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    private static Set<String> setOf(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }
}