# 案例 CASE-SQL-002：技能需求 Top-N 统计与执行计划调优

| 项 | 值 |
|---|---|
| 案例编码 | CASE-SQL-002 |
| 适用课程 | SE201 数据库原理 |
| 关联知识点 | KP-03 SQL 查询、KP-04 索引与执行计划 |
| 资源类型 | CASE（2 学时讲授 + 2 学时上机） |
| 对应需求 | REQ-06 热度、趋势与关联分析；REQ-05 技能标签体系与人工校正 |
| 对应验收 | AC-12 技能热度可查、AC-10 人工校正留痕（口径复核部分） |
| 涉及不变量 | INV-01 来源追溯、INV-09 隔离不统计 |
| 难度 | 进阶 |
| 建议先修 | SQL 聚合与 JOIN、`EXPLAIN` 基础、BTREE 复合索引最左前缀 |

> 本案例在首期数据集上完成：智联招聘数据库 2024，13,464 行原始数据，入库后 13,380 条招聘需求、11,855 个岗位、1,931 家企业、270 个城市，批次 `IMP202612032004590001`。查询全部运行在 MySQL 8.0。

---

## 1. 业务背景

课程组要回答一个具体问题：**2024 年上半年，长三角（江苏、浙江、上海、安徽）软件和信息技术服务业里，哪些技能被最多岗位要求？**

这个问题看起来就是一句 `GROUP BY`，但真正写出来会遇到四个坑：

1. 同一岗位要求多个技能，`COUNT(*)` 到底在数什么？
2. 表里有隔离数据、待补全数据、已关闭岗位，统计要不要算它们？
3. 技能名存在同义写法（`SpringBoot` / `Spring Boot` / `spring boot`），Top-N 会不会被拆成三条？
4. 数据量只有一万多行时怎么写都「很快」，但看板要求任意筛选都秒开，索引该怎么建？

本案例要求你给出**一条可解释的 SQL + 一份执行计划证据 + 一份口径说明**，三者缺一不可。

## 2. 学习目标

1. 能从业务问题定义统计口径：统计单位是「招聘需求（posting）」还是「岗位（job）」；
2. 能使用「可统计视图」而不是在每条 SQL 里重复写过滤条件，理解 INV-09 的工程落地方式；
3. 能写出稳定的 Top-N（并列时按名称排序），并解释 `COUNT(DISTINCT)` 与 `COUNT(*)` 的差异何时出现；
4. 能读懂 `EXPLAIN` 的 `type`、`key`、`rows`、`Extra`（`Using temporary` / `Using filesort`），判断复合索引是否被有效利用；
5. 能提出一个索引方案并用前后对比数据证明它有效，或证明它无效。

## 3. 数据与视图

### 3.1 相关表

| 表 | 关键字段 | 说明 |
|---|---|---|
| `job_posting` | `id`、`job_id`、`region_province`、`region_city`、`publish_date`、`publish_year`、`status` | 一条招聘需求 |
| `job` | `id`、`enterprise_id`、`data_status` | 岗位，`data_status` 非 ACTIVE 视为隔离 |
| `enterprise` | `id`、`data_status` | 企业 |
| `skill` | `id`、`skill_name` | 技能字典 |
| `job_skill` | `job_id`、`skill_id`、`posting_id`、`stat_eligible` | 岗位—技能关系；`stat_eligible` 是生成列 |
| `v_eligible_job_skill` | `job_skill_id`、`job_id`、`skill_id`、`posting_id` | 可统计口径视图 |

视图的定义只暴露一件事：**只有需求、岗位、企业三者都 ACTIVE，且该技能关系已生效时，才允许进入统计。**

```sql
-- 摘自 backend/data-service/src/main/resources/db/migration/V6__eligible_job_skill_view.sql
SELECT js.id, js.job_id, js.skill_id, js.posting_id
FROM job_skill js
JOIN job_posting jp ON jp.id = js.posting_id
JOIN job j ON j.id = jp.job_id
JOIN enterprise e ON e.id = j.enterprise_id
WHERE js.stat_eligible = 1
  AND jp.status = 'ACTIVE'
  AND j.data_status = 'ACTIVE'
  AND e.data_status = 'ACTIVE';
```

### 3.2 现有索引

| 表 | 索引 | 列 |
|---|---|---|
| `job_posting` | `idx_posting_region_date` | `(region_province, region_city, publish_date)` |
| `job_posting` | `idx_posting_job_date` | `(job_id, publish_date)` |
| `job_skill` | `idx_job_skill_skill` | `(skill_id, stat_eligible)` |
| `job_skill` | `uk_job_skill` | `(job_id, skill_id, posting_id)` |

## 4. 任务

### 任务 A：定义口径（先写文字，再写 SQL）

回答以下问题，写进 `case-report.md`：

1. 「技能需求数」的统计单位是 posting 还是 job？本项目一个 posting 对应一个 job，什么时候两者会不同？
2. 面议薪资的岗位要不要排除？隔离岗位要不要排除？由谁保证排除（业务 SQL 还是视图）？
3. 同义技能名在哪一层合并：采集、抽取、入库还是查询？每种选择的代价是什么？

### 任务 B：写 Top-10 查询

要求：

- 时间窗 `[2024-01-01, 2024-07-01)`，地区限定四省市；
- 只从 `v_eligible_job_skill` 取数，不允许在业务 SQL 里重复写 `stat_eligible = 1`；
- 输出 `skill_name`、`posting_cnt`，按需求数降序、技能名升序；
- 结果为空时返回空集而不是报错。

参考骨架（需要你补全或改写，不能直接抄）：

```sql
SELECT s.skill_name,
       COUNT(DISTINCT v.posting_id) AS posting_cnt
FROM v_eligible_job_skill v
JOIN skill s        ON s.id = v.skill_id
JOIN job_posting jp ON jp.id = v.posting_id
WHERE jp.region_province IN ('江苏省', '浙江省', '上海市', '安徽省')
  AND jp.publish_date >= '2024-01-01'
  AND jp.publish_date <  '2024-07-01'
GROUP BY s.id, s.skill_name
ORDER BY posting_cnt DESC, s.skill_name ASC
LIMIT 10;
```

**必做验证**：在同一时间窗内比较 `COUNT(*)` 与 `COUNT(DISTINCT v.posting_id)`，如果相等，解释唯一键 `uk_job_skill` 为什么能保证；如果不等，找出数据里哪条路径产生了重复。不要用「应该相等」代替验证。

### 任务 C：月度趋势

输出 2024 年 1–6 月每个月的 Top-5 技能矩阵（行=技能，列=月份，值=需求数）。要求：

- 先确定「Top-5」按整个半年总量排名，还是按月各自排名——两种口径的结果不同，必须在报告里说明选择；
- 用窗口函数或两次聚合实现均可，但要解释为什么不会漏掉某月无数据的技能（提示：`LEFT JOIN` 与 `WHERE` 的位置会改变语义）。

### 任务 D：执行计划与索引

1. 对任务 B 的 SQL 执行 `EXPLAIN ANALYZE`，记录 `actual time`、`rows`、`loops`；
2. 分别测试以下三种写法的执行计划：
   - 直接查视图；
   - 把视图展开成子查询后再过滤地区与时间；
   - 先按 `publish_date` 过滤再 JOIN。
3. 解释优化器为什么选择（或不选择）`idx_posting_region_date`：在 `region_province IN (...)` 之后，`publish_date` 的范围条件还能不能继续用于索引定位？`region_city` 没有被约束，对最左前缀有什么影响？
4. 提出一个候选索引（例如 `(region_province, publish_date)`），在**测试库**中创建并对比执行计划，给出「保留 / 放弃」的结论与理由；
5. 如果建议保留，写出可回滚的迁移脚本（`ALTER TABLE ... ADD INDEX` 与 `DROP INDEX` 成对出现），并说明上线窗口与锁表风险。

## 5. 预期产出

提交一个目录：

```text
case-sql-002/
  case-report.md          # 口径说明、SQL、结果、执行计划对比、索引结论
  top10.sql               # 任务 B
  trend.sql               # 任务 C
  explain-before.txt      # 优化前 EXPLAIN ANALYZE
  explain-after.txt       # 候选索引后的 EXPLAIN ANALYZE
  migration-optional.sql  # 候选索引迁移（含回滚注释）
```

参考结果形态（数字以你的库为准，不要求与下表完全相同）：

| skill_name | posting_cnt |
|---|---|
| Java | 1,024 |
| SQL | 903 |
| Spring Boot | 611 |
| MySQL | 540 |
| Redis | 387 |

> 注意：上表只是形态示例。如果你的库中 `job_skill` 尚未完成技能挂接，Top-N 可能为空——先确认 `SELECT COUNT(*) FROM job_skill WHERE stat_eligible=1`，再决定是否需要先执行技能分析任务（见 `scripts/` 与 AI 分析接口）。

## 6. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| AC-S1 | SQL 可执行、结果稳定、并列排序确定 | 同一数据上重复执行结果一致 |
| AC-S2 | 统计口径写明 posting/job、时间窗、地区、隔离规则 | 报告第 1 节完整 |
| AC-S3 | 只从可统计视图取数，未重复硬编码过滤条件 | 代码审查 |
| AC-S4 | `COUNT(*)` 与 `COUNT(DISTINCT)` 的差异有实测结论与解释 | 报告含对比查询与结论 |
| AC-S5 | 执行计划前后对比有 `actual time` / `rows` 证据 | 两份 EXPLAIN 文件 + 解读 |
| AC-S6 | 索引结论有取舍理由，迁移脚本可回滚 | 报告第 4 节 + SQL |
| AC-S7 | 隔离数据变化不影响结果 | 将一条记录对应的岗位 `job.data_status` 置为 `PENDING_COMPLETE` 前后对比 Top-N |

## 7. 讨论与追问

1. **为什么不直接 `SELECT skill_name, COUNT(*) FROM job_skill GROUP BY ...`？** —— 会漏掉岗位/企业隔离，且技能关系可能未生效。追问：如果某个岗位被合并（`data_status=MERGED`），它的历史需求应该算给谁？
2. **为什么 Top-N 要加 `s.skill_name ASC` 兜底？** —— 并列时数据库不保证顺序，看板会「跳」。追问：如果业务要求并列按首次出现时间排序，SQL 需要增加什么？
3. **`COUNT(DISTINCT posting_id)` 会不会拖慢查询？** —— 在 `job_skill` 唯一键下，每 posting 每技能至多一行，DISTINCT 是语义保险；如果出现一对多，先修数据而不是加 DISTINCT。追问：什么情况下应该改成 `COUNT(DISTINCT job_id)`？
4. **给 `(region_province, publish_date)` 建索引一定更快吗？** —— 数据量小、选择度高时可能全表扫描更优；写入变慢、占用空间是代价。追问：如何用 `EXPLAIN ANALYZE` 证明「快」不是偶然的缓存效应？
5. **视图会不会成为性能瓶颈？** —— MySQL 会合并或物化视图，取决于查询形态。追问：`EXPLAIN` 里出现 `DERIVED` 意味着什么？

## 8. 拓展任务（选做）

- 把 Top-N 做成参数化查询（时间窗、地区列表、N 均可传参），并防止 SQL 注入；
- 用 `EXPLAIN FORMAT=JSON` 提取 `cost_info`，比较两种索引方案的估算成本；
- 讨论「技能需求数」是否应该按企业去重（一家企业发 100 条同类岗位，是否等于 100 个需求）。这与产业分析的「需求热度」定义直接相关。

## 9. 参考实现位置

- 可统计口径视图：`backend/data-service/src/main/resources/db/migration/V6__eligible_job_skill_view.sql`
- 表与索引：`db-design.md` 中 `job_posting`、`job_skill`、`skill` 三节
- 看板取数现状（避免重复造口径）：`backend/data-service/src/main/java/cn/njuit/data/application/analysis/` 下的统计服务
- 数据集规模与批次：`AGENTS.md` §8、`scripts/` 下的导入脚本

> 提交要求：提交信息引用 `AC-12`，SQL 文件顶部用注释写明口径（统计单位、时间窗、隔离规则）。
