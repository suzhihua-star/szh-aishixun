# 案例 CASE-DATA-001：招聘数据清洗与归一

| 项 | 值 |
|---|---|
| 案例编码 | CASE-DATA-001 |
| 适用课程 | SE101 程序设计基础（为主）；SE201 数据库原理（数据准备部分） |
| 关联知识点 | KP-01 变量与类型、KP-02 控制结构 |
| 资源类型 | CASE（课堂案例，2 学时讲授 + 2 学时上机） |
| 对应需求 | REQ-01 多源数据导入、REQ-02 数据清洗与口径校验、REQ-03 来源追溯与版本更新 |
| 对应验收 | AC-27 数据集全量入库与字段归一、AC-03 重复数据合并、AC-04 缺失字段显式标记、AC-24 隔离数据不参与统计 |
| 涉及不变量 | INV-01 来源追溯、INV-06 版本留存、INV-07 来源准入、INV-08 导入幂等、INV-09 隔离不统计 |
| 难度 | 入门 |
| 建议先修 | Java 基础语法、字符串处理、`BigDecimal` 与整数运算 |

> 本案例使用的岗位名称、薪资写法与描述均来自项目首期数据集（智联招聘数据库 2024，13,464 行 × 19 列）的真实字段组合；企业名做了脱敏替换。数据规模与规则以 `spec.md` 与 `db-design.md` 为准。

---

## 1. 业务背景

产业数据库要回答的第一个问题不是「哪个技能最热」，而是「我们手里的数据能不能用」。招聘网站导出的表格是给人看的：薪资写成 `15-25K·13薪`、`8-12万/年`、`200-300元/天`、甚至 `面议`；学历写成 `本科`、`统招本科`、`本科及以上`；经验写成 `3-5年`、`经验不限`、`应届生`。这些值直接入库，后续任何统计都会失真。

本案例的任务是写一个**字段归一器**：把一行原始招聘记录转换成系统可以统计的结构化字段，并对无法归一的行做出明确的隔离或拒绝决定，而不是「猜一个值塞进去」。

## 2. 学习目标

完成本案例后，你应当能够：

1. 区分「原始值」「展示值」「统计值」三种数据形态，并说明为什么统计值必须单独存储；
2. 用 `String` / 正则 / 枚举把非结构化文本转换为确定类型，处理空值、异常值与边界情况；
3. 用整数（元/月）而不是 `double` 表示金额，解释浮点误差为什么不能进入统计口径；
4. 为每一行数据保留来源、批次、行号，满足 INV-01 与 INV-06；
5. 对不能归一的数据做「质量台账登记 + 岗位隔离」，理解 INV-09「隔离数据不进入统计」的实现含义。

## 3. 输入与输出

### 3.1 输入（节选，19 列中与本案例相关的 8 列）

| 企业名称 | 招聘岗位 | 工作城市 | 最低月薪 | 最高月薪 | 学历要求 | 要求经验 | 职位描述（截断） |
|---|---|---|---|---|---|---|---|
| 南京某软件公司 | Java 开发工程师 | 南京 | `15K` | `25K` | 本科 | 3-5年 | 负责订单服务开发，熟悉 Spring Boot、MySQL…… |
| 苏州某信息公司 | 前端开发工程师 | 苏州 | `8万/年` | `12万/年` | 统招本科 | 1-3年 | 负责管理后台，Vue3 + TypeScript…… |
| 杭州某科技公司 | 数据标注员 | 杭州 | `200元/天` | `300元/天` | 大专 | 经验不限 | 按规范完成文本标注…… |
| 上海某网络公司 | 算法工程师 | 上海 | `面议` | `面议` | 硕士及以上 | 5-10年 | 负责推荐算法…… |
| 合肥某制造企业 | IT 运维 | 合肥 | ``（空） | ``（空） | 不限 | 应届生 | 负责办公网络维护…… |

### 3.2 输出（写入 `job_posting` 的现有字段）

| 字段 | 实际类型 | 说明 |
|---|---|---|
| `salary_min` / `salary_max` | INT UNSIGNED NULL | 归一后的月薪下限/上限；无法归一为 NULL |
| `salary_negotiable` | TINYINT(1) NOT NULL DEFAULT 0 | 1=面议，0=有明确数值 |
| `education` | ENUM('UNLIMITED','JUNIOR','HIGH_SCHOOL','SECONDARY','COLLEGE','BACHELOR','MASTER','DOCTOR','EMBA') | 归一后的学历 |
| `education_raw` / `experience_raw` | VARCHAR(32) | 原始文本，供复核 |
| `experience_min` / `experience_max` | TINYINT UNSIGNED | 经验年限区间，NULL 表示不限 |
| `batch_id` / `import_row_no` / `imported_at` / `imported_by` | — | 批次、行号、时间、操作人（INV-01） |
| `status` | ENUM('ACTIVE','CLOSED','EXPIRED') | 需求状态；统计只取 ACTIVE |

> **先看清楚再动手**：当前表**没有** `salary_months`（13 薪）、`salary_basis`（月/日/年口径）、`salary_raw`（薪资原文）、`data_status`（岗位级隔离）这些字段。这带来三个真实取舍，本案例要求在报告里明确回答：
> 1. 13 薪信息不落库，是否可以接受？如果不可接受，新增字段还是放进扩展 JSON？
> 2. 日薪折算成月薪后，口径信息丢失，后续无法区分「原生月薪」与「折算月薪」，怎么办？
> 3. 岗位隔离目前只能借 `job.data_status=PENDING_COMPLETE`（岗位级）或 `quality_issue` 台账表达，`job_posting` 本身没有隔离状态。这样设计的代价是什么？

## 4. 归一规则（业务规则，必须先于代码确定）

| 编号 | 规则 | 示例 | 失败时 |
|---|---|---|---|
| R1 | 同一行薪资上下限必须可比较：归一后 `min ≤ max`，否则登记 `quality_issue(issue_type='CONFLICT')` 并隔离岗位 | `20K-15K` | `quality_issue` + 岗位隔离 |
| R2 | 月薪统一为「元/月」整数；`K` 按 1000、`万/年` 按 `×10000÷12` 四舍五入到元 | `8万/年 → 6667` | — |
| R3 | `·13薪` 不并入月薪，避免把年终奖摊进月薪口径；当前表无 `salary_months` 字段，先记录设计缺口，**不得自行改表后当作已完成** | `15-25K·13薪` | — |
| R4 | 日薪按每月 21.75 个工作日折算；折算口径当前无处落库，须在报告中说明如何保留 | `200元/天 → 4350` | — |
| R5 | `面议`/空值 → `salary_negotiable=1`，数值留 NULL；**不得用 0 或均值填充** | `面议` | — |
| R6 | 归一后月薪 > 100 万或 < 1000 元视为异常：登记 `quality_issue(issue_type='OUTLIER')`，岗位 `data_status` 置 `PENDING_COMPLETE`，不进入统计 | `999K/天` | `quality_issue` + 岗位隔离 |
| R7 | 学历/经验无法映射时保留 `*_raw`。`education` 是 NOT NULL 且没有 `UNKNOWN`，只能暂写 `UNLIMITED`，但必须登记 `quality_issue(issue_type='MISSING')` 并隔离岗位，报告中注明这是枚举缺口，不能把 `UNLIMITED` 长期当作“未知” | `统招本科` → `BACHELOR`；`保密` → 登记缺失 | `quality_issue` + 岗位隔离 |

> 讨论点：R3 与 R4 改变了「月薪」的统计口径。请说明如果直接把 13 薪摊入月薪、或把日薪乘以 30，会怎样影响「南京 Java 岗位平均月薪」这个看板指标。

## 5. 实现步骤

### 步骤 1：先写规则表与测试样例（不写业务代码）

在 `src/test/resources/cleaning-samples.csv` 中准备至少 12 行样例：正常月薪、年薪、日薪、面议、空值、上下限颠倒、超大值、学历写作 `统招本科`、经验写作 `经验不限`。每行标注期望的 `salary_min`、`salary_max`、`salary_negotiable`、`education`，以及隔离时应登记的 `quality_issue.issue_type`。

### 步骤 2：定义值对象

```java
public final class MonthlySalary {
    private final Integer min;      // 元/月，可空
    private final Integer max;
    private final boolean negotiable;
    private final int months;       // 默认 12

    // 构造器内校验 min <= max，违反抛 SalaryConflictException
}
```

要求：金额只用 `int`/`Integer`；解析中间结果可用 `BigDecimal`，最终 `setScale(0, RoundingMode.HALF_UP)`；禁止在实体里出现 `double salary`。

### 步骤 3：实现解析器（策略 + 优先级）

```text
parse(rawMin, rawMax):
  1. trim、全角转半角、去掉千分位逗号
  2. 命中「面议/薪资面议/待遇面议」→ negotiable=true, min=max=null
  3. 命中「元/天」「元/日」→ 数值 × 21.75，解析中间量 basis=DAILY（不落库）
  4. 命中「万/年」「万元/年」→ 数值 × 10000 / 12，basis=ANNUAL（不落库）
  5. 命中「K」「千」→ 数值 × 1000，basis=MONTHLY
  6. 命中纯数字 → 视为元/月
  7. 其余 → 解析失败：登记 quality_issue，隔离岗位
```

注意 `15-25K` 这种「区间共享一个单位后缀」的写法：不能只解析第一个数字。区间拆分应先按 `-`/`~`/`至` 切分，再看单位出现在哪一侧。

### 步骤 4：归一结果落库

- `salary_min/max`、`salary_negotiable` 写统计字段；
- 学历/经验原文写 `education_raw` / `experience_raw`；薪资原文当前无字段可落，属已知缺口，报告中必须写明（INV-01 的追溯目前只能追到批次与行号，追不到薪资原文）；
- 同一 `(source_id, external_id)` 或同一 `dedupe_key` 重复导入时走幂等逻辑（见 CASE-TX-003），不得产生第二行；
- 异常行登记 `quality_issue`，岗位置 `data_status=PENDING_COMPLETE` 隔离；隔离岗位不进入 `v_eligible_job_skill`，也不进入任何统计（INV-09）。

## 6. 预期结果（可直接用于批改）

| 原始值 | salary_min | salary_max | negotiable | 说明 |
|---|---|---|---|---|
| `15K-25K` | 15000 | 25000 | 0 | R2 |
| `15-25K·13薪` | 15000 | 25000 | 0 | R3；13 薪信息不落库，报告中说明 |
| `8-12万/年` | 6667 | 10000 | 0 | R2，四舍五入 |
| `200-300元/天` | 4350 | 6525 | 0 | R4；折算口径无处落库，报告中说明 |
| `面议` | NULL | NULL | 1 | R5 |
| `20K-15K` | NULL | NULL | 0 | R1，登记 `quality_issue` 并隔离岗位 |
| ``（空） | NULL | NULL | 0 | 登记缺失，不阻断整批 |

批改时重点看：是否用 `double`、是否把面议填 0、是否把 13 薪摊进月薪、隔离岗位是否误入统计。

## 7. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| AC-D1 | 12 条样例全部得到表中期望值 | 单元测试全绿 |
| AC-D2 | 上下限颠倒的行登记 `quality_issue` 且对应岗位被隔离 | 断言 `quality_issue` 记录、`job.data_status='PENDING_COMPLETE'`、岗位不在统计视图 |
| AC-D3 | 面议/空值不被填充为 0 或均值 | 断言 `salary_min IS NULL` 且 `salary_negotiable=1` |
| AC-D4 | 每行可追到批次与行号；学历/经验原文保留 | 查询 `batch_id`、`import_row_no`、`education_raw`、`experience_raw`；并书面说明薪资原文的缺口 |
| AC-D5 | 隔离岗位不出现在 `v_eligible_job_skill` 及看板统计中 | 对比隔离前后看板数字不变 |
| AC-D6 | 重复导入同一文件不新增行 | 见 CASE-TX-003 的幂等断言 |

## 8. 常见错误与追问

1. **用 `double` 存薪资**：`0.1 + 0.2 != 0.3`，汇总 13,380 行后误差可达数元，且无法解释。→ 追问：为什么数据库字段是 `INT` 而不是 `DECIMAL`？两种都行，但要说明取舍。
2. **面议填 0**：会把平均值拉低，且无法与「月薪 0 元」区分。→ 追问：看板口径应该排除面议还是单列「面议占比」？
3. **13 薪摊入月薪**：同一岗位在「月薪」与「年包」两个口径下排名可能不同。→ 追问：如果要回答「年包 20 万以上岗位占比」，应该新增什么字段？
4. **只保留归一值、丢弃原文**：复核时无法判断是解析错还是源数据错。学历/经验有 `*_raw` 兜底，但薪资原文当前没有字段，这是真实缺口。→ 追问：补 `salary_raw` 字段，还是把原始行整体存进批次文件/对象存储？两种做法对 INV-01 与查询性能各有什么影响？
5. **隔离 = 删除**：违反 INV-06，且质量看板无法统计隔离率。→ 追问：隔离数据保留多久、由谁清理？

## 9. 拓展任务（选做）

- 为「薪资面议」设计一个置信度：根据岗位名称、经验要求、城市推断一个薪资区间，但必须标注 `estimated=true`，且不进入正式统计。讨论这与 INV-04「AI 结果分级生效」的关系。
- 把 12 条样例扩充到 100 条，统计各类异常占比，输出一份数据质量简报（可对接 `docs/release-checklist.md` 中的质量门）。

## 10. 参考实现位置

- 归一与入库主流程：`backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`
- 幂等判定：`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicy.java`
- 表结构与约束：`db-design.md` 中 `job_posting`、`import_batch` 两节
- 已有整包入库测试（可参考测试组织方式）：`backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`

> 提交要求：提交信息与测试方法名引用 `AC-03` / `AC-04`，例如 `salaryParser_handlesAnnualAndDailyBasis_AC03`。
