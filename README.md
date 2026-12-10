# slowq · 离线 SQL 慢查询日志分析器

> 把散落在 MySQL 慢查询日志里的 SQL 拖进去，本地就能得到「哪条 SQL 最慢、最频繁、扫描了多少行」，
> 不装 ELK、不装 agent、不装重监控。

[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](./LICENSE)
[![Java](https://img.shields.io/badge/Java-8%2B-orange.svg)]()

> 当前为 **M1**：只做 MySQL 慢日志 → 归一化/指纹 → TopN 文本报告 + JSON。
> 不做 Web、存储、Druid（AST 归一化留待 M2 通过 SPI 接入）。

---

## 一句话价值

**相同结构的 SQL 只差参数值时，归一化后是同一个指纹（fingerprint），再按指纹聚合出 TopN，
让「参数值把统计打散」这件事不再发生。**

```sql
-- 两条日志里看似不同的 SQL
SELECT * FROM orders WHERE user_id = 1001 AND status = 'PAID';
SELECT * FROM orders WHERE user_id = 2002 AND status = 'PAID';

-- 归一化后是同一条模板
select * from orders where user_id = ? and status = ?
```

---

## 📦 模块结构

| 模块 | 说明 |
| --- | --- |
| `slowq-core` | 归一化/指纹引擎、聚合器、核心模型，**零第三方运行时依赖**，可单独使用 |
| `slowq-input-mysql` | MySQL 慢日志流式解析，产出 `RawSqlEvent` |
| `slowq-cli` | 命令行入口：读慢日志 → pipeline → TopN 文本报告 / JSON |
| `slowq-samples` | 示例慢日志 + 一行命令演示 |

---

## 🚀 快速开始

前置：JDK 8 + Maven 3。

```bash
# 构建 + 跑全部测试
mvn -B clean test

# 一行命令演示（内置样例慢日志）
slowq-samples/run-demo.cmd
```

直接分析你自己的慢日志文件：

```bash
java -cp "slowq-cli/target/classes;slowq-input-mysql/target/classes;slowq-core/target/classes" \
  io.github.thegirlfarawaytown.cli.Main analyze /path/to/slow.log --top 10

# JSON 输出
java -cp "..." io.github.thegirlfarawaytown.cli.Main /path/to/slow.log --json

# 关闭 LIMIT/OFFSET 参数化（此时 LIMIT 20 与 LIMIT 50 会被视为不同模板）
java -cp "..." io.github.thegirlfarawaytown.cli.Main /path/to/slow.log --parameterize-limit false
```

---

## ⚙️ M1 归一化规则

| 输入片段 | 归一化后 |
| --- | --- |
| `id = 123` | `id = ?` |
| `name = 'Alice'` | `name = ?`（正确处理 `''` / `\'` 转义） |
| `status IN (1, 2, 3)` | `status IN (?)` |
| `b BETWEEN 1 AND 2` | `b BETWEEN ? AND ?` |
| `is_deleted = FALSE` / `b = NULL` | `is_deleted = ?` / `b = ?` |
| `IS NULL` / `IS NOT NULL` | 保留（`is null` / `is not null`） |
| `LIMIT 20 OFFSET 40` | `LIMIT ? OFFSET ?`（可配置关闭） |
| `ORDER BY create_time` | 保持不变（列名是结构） |
| `` `user` ``（反引号） | 标识符，保留；`"x"`（双引号）按字符串 → `?` |

指纹 = `"v1:" + sha256(template) 前 16 位 hex`，`parseMode` 当前固定为 `"lexer"`。

---

## 📊 实际输出示例

用仓库内置的 `slowq-samples/src/main/resources/samples/mysql-slow.log`（6 条慢查询）跑出来：

```
=== slowq · MySQL slow query TopN report ===
Total queries:     6
Unique templates:  3

Rank  Count  Avg(ms)   P99    Template
1     3      2415.3    2500   select * from orders where user_id = ? and status = ?
2     1      3900.0    3900   select * from audit_log where created_at between ? and ?
3     2      1075.0    1100   select id, title from posts where status in (?) order by created_at desc limit ?
```

可见：参数值被折叠（`user_id = ?`）、`IN (1,2,3)` 折叠为 `IN (?)`、
`BETWEEN '..' AND '..'` 折叠为 `BETWEEN ? AND ?`、`LIMIT 20` 折叠为 `LIMIT ?`，
6 条脏日志收敛成 3 个可行动的模板。

---

## ✅ 构建与测试

```bash
mvn clean test
```

| 模块 | 测试数 |
| --- | --- |
| `slowq-core` | 25（其中归一化边界用例 16 个） |
| `slowq-input-mysql` | 4 |
| `slowq-cli` | 8 |
| **合计** | **37，全部通过** |

---

## 🏗️ 架构

```
MysqlSlowLogParser ──流式──▶ RawSqlEvent
                                   │
                                   ▼
                           SqlNormalizer (SPI ← MySqlDialect → LexerSqlNormalizer)
                                   │  NormalizedSql {template, fingerprint, parseMode}
                                   ▼
                           SqlAggregator（按 fingerprint 聚合 + P50/P95/P99）
                                   │
                                   ▼
                       CLI：TopN 文本报告 / JSON
```

`slowq-core` 不依赖任何输入源/方言实现；`SqlDialect` / `SqlNormalizer` 均为 SPI，
M2 接入 Druid AST 时无需改动 core 其他模块。

---

## ⚠️ M1 已知取舍与风险

- **词法归一化的固有限制**（规划 §3.3 L2 层自认）：`ORDER BY 1`（按位置排序）会被折叠为
  `order by ?`，`IN (SELECT ...)` 子查询不折叠但内部仍递归归一化；函数名/标识符大小写按
  约定保留（只有关键字小写）。M2 用 AST 校验时这些歧义将被消除。
- 双引号按 MySQL 默认语义作字符串处理（未开 `ANSI_QUOTES`）。
- 慢日志里的 `SET timestamp=...;` 等管理语句会被跳过；`/*! ... */` 版本注释 M1 按普通注释剥离。
- 聚合为纯内存实现，超大日志的内存上限保护/采样留到 M3。

---

## 🤝 贡献

```bash
mvn clean test        # 编译 + 全部测试
```

## 🔗 相关项目

同一系列的小而美 Java 组件（都是 Java 8 起步、Maven 多模块、单 jar 可用）：

| 项目 | 说明 |
| --- | --- |
| [log-mask](https://github.com/thegirlfarawaytown/log-mask) | 日志脱敏：零侵入拦截日志输出，多框架 / 多策略 / SPI 扩展 |
| [idempotent](https://github.com/thegirlfarawaytown/idempotent) | 注解式幂等：`@Idempotent` 一行注解防重复提交，内存 / Redis 双实现 |
| **slowq**（本项目） | 离线 SQL 慢查询分析：慢日志归一化成指纹，输出 TopN 报告 |

## 📄 License

[Apache License 2.0](./LICENSE) © 2026 thegirlfarawaytown