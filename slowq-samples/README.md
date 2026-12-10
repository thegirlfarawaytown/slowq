# slowq-samples

一个小的 MySQL 慢查询日志样例 + 一行命令即可跑的演示。

## 样例内容

`src/main/resources/samples/mysql-slow.log` 模拟了 6 条慢日志，覆盖三种等价模板：

| 模板（归一化后） | 出现次数 | 归一化要点 |
| --- | --- | --- |
| `select * from orders where user_id = ? and status = ?` | 3 | 参数值折叠 |
| `select id, title from posts where status in (?) order by created_at desc limit ?` | 2 | `IN` 折叠 + `LIMIT` 折叠 |
| `select * from audit_log where created_at between ? and ?` | 1 | `BETWEEN ? AND ?` |

## 运行

前置：`mvn` 与 `java`（JDK 8）在 `PATH` 上。

```bash
# 方式一：项目根目录执行脚本
slowq-samples/run-demo.cmd

# 方式二：手动两行
mvn -B -q -pl slowq-cli,slowq-input-mysql,slowq-core -am package -DskipTests
java -cp "slowq-cli/target/classes;slowq-input-mysql/target/classes;slowq-core/target/classes" \
  io.github.thegirlfarawaytown.cli.Main slowq-samples/src/main/resources/samples/mysql-slow.log --top 5
```

> 例行沙箱工具链（绝对路径）可见根 `README.md` 的「构建」一节。