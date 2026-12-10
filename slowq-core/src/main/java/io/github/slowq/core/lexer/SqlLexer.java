package io.github.slowq.core.lexer;

import java.util.ArrayList;
import java.util.List;

/**
 * 自写 SQL 词法状态机（M1 不引 Druid，AST 接入留到 M2）。
 *
 * <p>仅实现 MySQL 语义：剥离 {@code --} / {@code #} / {@code /* *}{@code /} 注释；
 * 反引号为标识符；单/双引号为字符串（支持 {@code ''} 与 {@code \'} 转义）。</p>
 */
final class SqlLexer {

    private static final String[] TWO_CHAR_OPS = {
        "<=", ">=", "<>", "!=", ":=", "||", "&&", "->", "->>"
    };

    private SqlLexer() {
    }

    static List<Token> tokenize(String sql) {
        List<Token> out = new ArrayList<>();
        if (sql == null || sql.isEmpty()) {
            return out;
        }
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            // 注释：MySQL 的 # 到行尾
            if (c == '#') {
                i = skipLineComment(sql, i);
                continue;
            }
            // 注释：-- 需后跟空白（或行尾）才视为注释，避免与 "-- 运算"撞车
            if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-'
                    && (i + 2 >= n || Character.isWhitespace(sql.charAt(i + 2)))) {
                i = skipLineComment(sql, i);
                continue;
            }
            // 注释：/* ... */
            if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                i = skipBlockComment(sql, i);
                continue;
            }
            // 字符串
            if (c == '\'' || c == '"') {
                int e = readString(sql, i);
                out.add(new Token(Token.Type.STRING, sql.substring(i, e)));
                i = e;
                continue;
            }
            // 反引号标识符
            if (c == '`') {
                int e = readQuotedIdent(sql, i);
                out.add(new Token(Token.Type.QUOTED_IDENT, sql.substring(i, e)));
                i = e;
                continue;
            }
            // 数字（含 .5 与 0x/0b）
            if (isDigit(c) || (c == '.' && i + 1 < n && isDigit(sql.charAt(i + 1)))) {
                int e = readNumber(sql, i);
                out.add(new Token(Token.Type.NUMBER, sql.substring(i, e)));
                i = e;
                continue;
            }
            // 标识符 / 关键字
            if (isIdentStart(c)) {
                int e = readIdent(sql, i);
                out.add(new Token(Token.Type.WORD, sql.substring(i, e)));
                i = e;
                continue;
            }
            // 双字符运算符
            if (i + 1 < n) {
                String two = sql.substring(i, i + 2);
                boolean matched = false;
                for (String op : TWO_CHAR_OPS) {
                    if (op.equals(two)) {
                        out.add(new Token(Token.Type.SYMBOL, two));
                        i += 2;
                        matched = true;
                        break;
                    }
                }
                if (matched) {
                    continue;
                }
            }
            // 单字符符号
            out.add(new Token(Token.Type.SYMBOL, String.valueOf(c)));
            i++;
        }
        return out;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isHex(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_' || c == '$';
    }

    private static boolean isIdentPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    /** 跳过行注释，指针停在换行符（由外层空白逻辑继续吃掉）。 */
    private static int skipLineComment(String s, int i) {
        int n = s.length();
        i++;
        while (i < n && s.charAt(i) != '\n' && s.charAt(i) != '\r') {
            i++;
        }
        return i;
    }

    private static int skipBlockComment(String s, int i) {
        int n = s.length();
        i += 2;
        while (i < n) {
            if (s.charAt(i) == '*' && i + 1 < n && s.charAt(i + 1) == '/') {
                return i + 2;
            }
            i++;
        }
        return n; // 未闭合则吞到结尾
    }

    /** 读取单/双引号字符串，正确解析 {@code \x} 与双写引号转义。 */
    private static int readString(String s, int i) {
        int n = s.length();
        char quote = s.charAt(i);
        i++;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\\') {
                i += 2; // MySQL 反斜杠转义：跳过被转义字符
                continue;
            }
            if (c == quote) {
                if (i + 1 < n && s.charAt(i + 1) == quote) {
                    i += 2; // '' / "" 双写转义
                    continue;
                }
                return i + 1; // 闭合引号
            }
            i++;
        }
        return n; // 未闭合则吞到结尾
    }

    /** 读取反引号标识符，支持 `` 双写转义。 */
    private static int readQuotedIdent(String s, int i) {
        int n = s.length();
        i++;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '`') {
                if (i + 1 < n && s.charAt(i + 1) == '`') {
                    i += 2;
                    continue;
                }
                return i + 1;
            }
            i++;
        }
        return n;
    }

    /** 读取数字：十进制（含小数/指数）、0x 十六进制、0b 二进制。 */
    private static int readNumber(String s, int i) {
        int n = s.length();
        if (i + 1 < n && s.charAt(i) == '0'
                && (s.charAt(i + 1) == 'x' || s.charAt(i + 1) == 'X')) {
            i += 2;
            while (i < n && isHex(s.charAt(i))) {
                i++;
            }
            return i;
        }
        if (i + 1 < n && s.charAt(i) == '0'
                && (s.charAt(i + 1) == 'b' || s.charAt(i + 1) == 'B')) {
            i += 2;
            while (i < n && (s.charAt(i) == '0' || s.charAt(i) == '1')) {
                i++;
            }
            return i;
        }
        int start = i;
        while (i < n && isDigit(s.charAt(i))) {
            i++;
        }
        if (i < n && s.charAt(i) == '.' && i + 1 < n && isDigit(s.charAt(i + 1))) {
            i++;
            while (i < n && isDigit(s.charAt(i))) {
                i++;
            }
        }
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (s.charAt(j) == '+' || s.charAt(j) == '-')) {
                j++;
            }
            if (j < n && isDigit(s.charAt(j))) {
                i = j;
                while (i < n && isDigit(s.charAt(i))) {
                    i++;
                }
            }
        }
        return i == start ? start + 1 : i;
    }

    private static int readIdent(String s, int i) {
        int n = s.length();
        int j = i;
        while (j < n && isIdentPart(s.charAt(j))) {
            j++;
        }
        return j;
    }
}