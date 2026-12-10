package io.github.slowq.core;

import io.github.slowq.core.lexer.LexerSqlNormalizer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LexerSqlNormalizerTest {

    private final SqlNormalizer normalizer = new LexerSqlNormalizer(NormalizerConfig.defaults());

    private static SqlNormalizer normalizer(boolean parameterizeLimit) {
        return new LexerSqlNormalizer(
                NormalizerConfig.builder().parameterizeLimit(parameterizeLimit).build());
    }

    private NormalizedSql n(String sql) {
        return normalizer.normalize(sql, "mysql");
    }

    // 1. 参数值不同 → 同一 fingerprint（聚合不会被参数打散）
    @Test
    void sameFingerprintForDifferentIntParams() {
        NormalizedSql a = n("SELECT * FROM orders WHERE user_id = 1001");
        NormalizedSql b = n("SELECT * FROM orders WHERE user_id = 2002");

        assertEquals("select * from orders where user_id = ?", a.getTemplate());
        assertEquals(a.getFingerprint(), b.getFingerprint());
        assertEquals("lexer", a.getParseMode());
    }

    // 2. IN 列表折叠为单个占位符
    @Test
    void foldsInList() {
        assertEquals("select * from t where status in (?)",
                n("SELECT * FROM t WHERE status IN (1, 2, 3)").getTemplate());
        // 不同长度/不同字面量的 IN 列表应折叠为同一模板
        assertEquals(n("SELECT * FROM t WHERE status IN (1, 2, 3)").getFingerprint(),
                n("SELECT * FROM t WHERE status IN (9, 8, 7, 6)").getFingerprint());
    }

    // 3. IN 子查询不能被误折叠（仍是结构，保留内部归一化）
    @Test
    void doesNotFoldInSubquery() {
        assertEquals("select * from t where id in (select id from u where n = ?)",
                n("SELECT * FROM t WHERE id IN (SELECT id FROM u WHERE n=1)").getTemplate());
    }

    // 4. 字符串双写引号转义 '' 不能截断成两段
    @Test
    void handlesDoubledQuoteEscape() {
        assertEquals("select ?", n("SELECT 'it''s'").getTemplate());
        assertEquals(n("SELECT 'it''s'").getFingerprint(), n("SELECT 'x'").getFingerprint());
    }

    // 5. 字符串反斜杠转义 \' 不能截断成两段
    @Test
    void handlesBackslashEscape() {
        String sql = "SELECT 'a\\'b'";
        assertEquals("select ?", n(sql).getTemplate());
    }

    // 6. 注释（-- / # / /* */）剥离，注释内容不参与指纹
    @Test
    void stripsComments() {
        String sql = "SELECT /* block */ 1 -- line\n"
                + "FROM t # hash\n"
                + "WHERE id = 5";
        assertEquals("select ? from t where id = ?", n(sql).getTemplate());
    }

    // 7. LIMIT/OFFSET 参数化开关
    @Test
    void limitOffsetSwitch() {
        String sql = "SELECT * FROM t ORDER BY id LIMIT 20 OFFSET 40";
        assertEquals("select * from t order by id limit ? offset ?",
                n(sql).getTemplate());
        assertEquals("select * from t order by id limit 20 offset 40",
                normalizer(false).normalize(sql, "mysql").getTemplate());
        assertEquals("select * from t limit ?, ?",
                n("SELECT * FROM t LIMIT 10, 5").getTemplate());
    }

    // 8. 数字被替换，但标识符里的数字（col1 / t2.value2）不被误伤
    @Test
    void numbersVsIdentifiers() {
        assertEquals("select col1, t2.value2 from t2 where col1 > ? and active = ?",
                n("SELECT col1, t2.value2 FROM t2 WHERE col1 > 5 AND active = 1").getTemplate());
    }

    // 9. 大小写 / 冗余空白规范化到同一模板与指纹
    @Test
    void caseAndWhitespaceNormalization() {
        String a = "SELECT\t*\nFROM\torders WHERE user_id=1";
        String b = "select * from orders where user_id = 1";
        NormalizedSql na = n(a);
        NormalizedSql nb = n(b);
        assertEquals("select * from orders where user_id = ?", na.getTemplate());
        assertEquals(na.getFingerprint(), nb.getFingerprint());
    }

    // 10. 指纹版本前缀 + 稳定性（同一模板永远得到同一指纹）
    @Test
    void fingerprintPrefixAndStability() {
        NormalizedSql x = n("select * from t where id = ?");
        assertEquals("v1:", x.getFingerprint().substring(0, 3));
        assertEquals(19, x.getFingerprint().length());
        assertEquals(x.getFingerprint(), Fingerprint.of(x.getTemplate()));
        assertNotEquals(x.getFingerprint(), n("select * from t where name = ?").getFingerprint());
    }

    // 11. MySQL 语义：反引号 = 标识符保留，双引号 = 字符串
    @Test
    void backtickIdentPreservedAndDoubleQuoteAsString() {
        String sql = "SELECT `order` FROM `user` WHERE `user`.name = \"Alice\"";
        assertEquals("select `order` from `user` where `user`.name = ?",
                n(sql).getTemplate());
    }

    // 12. IS NULL / IS NOT NULL 保留关键字，值位置的 NULL 折叠为 ?
    @Test
    void isNullKeptAsKeyword() {
        String sql = "SELECT * FROM t WHERE a IS NULL AND b = NULL AND c IS NOT NULL";
        assertEquals("select * from t where a is null and b = ? and c is not null",
                n(sql).getTemplate());
    }

    // 13. BETWEEN 两支各一占位符
    @Test
    void betweenLiteral() {
        assertEquals("select * from t where b between ? and ?",
                n("SELECT * FROM t WHERE b BETWEEN 10 AND 20").getTemplate());
    }

    // 14. 负数/一元符号：值位置的负号并入字面量，算式里的负号保留
    @Test
    void negativeNumberSign() {
        assertEquals("select * from t where balance = ?",
                n("SELECT * FROM t WHERE balance = -5").getTemplate());
        assertEquals(n("SELECT * FROM t WHERE balance = -5").getFingerprint(),
                n("SELECT * FROM t WHERE balance = 3").getFingerprint());
        assertEquals("select * from t where a = b - ?",
                n("SELECT * FROM t WHERE a = b - 5").getTemplate());
    }

    // 15. 空串 / null 安全返回空模板
    @Test
    void handlesNullOrEmpty() {
        assertTrue(n("").getTemplate().isEmpty());
        assertTrue(n(null).getTemplate().isEmpty());
    }

    // 16. 布尔字面量在值位置折叠为 ?
    @Test
    void booleanLiteralAsValue() {
        assertEquals("select * from t where is_deleted = ?",
                n("SELECT * FROM t WHERE is_deleted = FALSE").getTemplate());
    }
}