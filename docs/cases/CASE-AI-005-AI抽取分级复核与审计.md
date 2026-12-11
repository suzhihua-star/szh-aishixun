# 案例 CASE-AI-005：AI 抽取的分级生效、人工复核与审计留痕

| 项 | 值 |
|---|---|
| 案例编码 | CASE-AI-005 |
| 适用课程 | 软件工程综合实践（为主）；SE301 软件测试（验证部分） |
| 关联知识点 | KP-02 控制结构、KP-06 单元测试 |
| 资源类型 | PROJECT（课程项目，3–4 人一组，3 周） |
| 对应需求 | REQ-04 岗位文本智能抽取、REQ-05 技能标签体系与人工校正 |
| 对应验收 | AC-07 抽取结果分级、AC-08 关键字段需复核、AC-09 低风险字段直接生效、AC-10 人工校正留痕 |
| 涉及不变量 | INV-02 审计只读、INV-04 AI 分级、INV-06 版本留存、INV-09 隔离不统计 |
| 难度 | 高阶 |
| 建议先修 | 状态机、Spring 事务、策略模式、JUnit 5 参数化测试 |

---

## 1. 业务背景

招聘 JD 里写着「熟悉 Spring Boot、MySQL，了解 Redis 者优先」。系统用大模型从中抽取「技能」候选，但 AI 会犯错：把「Redis 优先」抽成硬性要求、把「Java 开发」抽成技能 Java、把「3 年经验」误抽成技能。直接让 AI 结果进统计，就是在用不确定的输入生成看起来精确的看板。

项目用 INV-04 建立分级规则：

- **关键字段（KEY）**：未经人工复核，一律不生效；
- **低风险字段（LOW）**：置信度达到阈值且带模型版本，可自动生效，但必须记录置信度与模型版本；
- 无论哪条路径，人工复核通过后即生效，并记录复核人、时间与结论。

本案例要求你**验证这条规则真的被执行**，并补齐「重跑覆盖人工结论」「审计缺失」这两个真实风险点。

## 2. 学习目标

1. 能把一条自然语言规则（INV-04）拆成可判定的决策表：风险等级 × 置信度 × 模型版本 × 人工动作；
2. 能读懂并复用策略类 `EligibilityPolicy`，而不是在 Service 里散落 `if`；
3. 能证明「关键字段未复核 = 不进入统计」，并用 `stat_eligible` 生成列解释数据库如何兜底；
4. 能设计复核动作的审计记录，满足 INV-02 与 AC-10；
5. 能发现「重跑抽取覆盖人工结论」这类状态回退问题，并给出保留历史的方案。

## 3. 现状：代码里的两个事实

### 3.1 决策策略已实现

```java
// backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/EligibilityPolicy.java
public EligibilityDecision decide(RiskLevel risk, Double confidence,
                                  String modelVersion, boolean manuallyApproved) {
    if (manuallyApproved) {
        return new EligibilityDecision(true, ExtractionReviewStatus.APPROVED, confidence, modelVersion);
    }
    if (risk == RiskLevel.LOW && confidence != null && confidence >= confidenceThreshold
            && modelVersion != null && !modelVersion.trim().isEmpty()) {
        return new EligibilityDecision(true, ExtractionReviewStatus.AUTO_APPROVED, confidence, modelVersion);
    }
    return new EligibilityDecision(false, ExtractionReviewStatus.PENDING, confidence, modelVersion);
}
```

阈值由 `ExtractTaskService.AUTO_APPROVE_THRESHOLD = 0.80` 传入（注释写明「与 constitution P4 一致」）。

### 3.2 但当前抽取 Worker 把所有候选都标成 KEY

```java
// backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractWorker.java（节选）
recordResult(taskId, jobId, postingId, candidateText, skillId, candidateType,
        confidence, "KEY", response.getModelVersion(), operatorId);
```

结果是：`AUTO_APPROVED` 分支在单元测试里被覆盖，但在真实抽取链路中**从未触发**。这不是 bug，而是有意的保守默认值——但它意味着：

- 「低风险自动生效」目前只是纸面能力；
- 如果未来打开自动生效，必须证明误放行率可接受；
- 你不能假设「代码里有 = 线上生效」。

## 4. 任务

### 任务 A：把规则写成决策表与测试（个人，2 天）

补全决策表，每个格子给出期望状态与是否 `stat_eligible`：

| 风险 | 置信度 | 模型版本 | 人工动作 | 期望 review_status | 进入统计？ |
|---|---|---|---|---|---|
| KEY | 0.99 | `mimo-extract-1.0` | 无 | PENDING | 否 |
| KEY | 0.40 | `mimo-extract-1.0` | 通过 | APPROVED | 是 |
| LOW | 0.80 | `mimo-extract-1.0` | 无 | AUTO_APPROVED | 是 |
| LOW | 0.79 | `mimo-extract-1.0` | 无 | PENDING | 否 |
| LOW | 0.95 | `null` / 空白 | 无 | PENDING | 否 |
| LOW | 空值 | `mimo-extract-1.0` | 无 | PENDING | 否 |
| KEY | 0.99 | `mimo-extract-1.0` | 驳回 | REJECTED | 否 |

要求：用 JUnit 5 参数化测试（`@ParameterizedTest` + `@CsvSource`）覆盖全部行，并额外测试阈值边界（0.7999 / 0.8000）。参考已有 `EligibilityPolicyTest`，但**不要复制**，要扩展到本项目真实的字段组合。

### 任务 B：让自动生效路径可实验（个人，2 天）

当前 Worker 硬编码 `"KEY"`。请设计一个可开关、可度量、可回滚的方案，使低风险字段能走 `AUTO_APPROVED`：

- 字段风险分级从哪来？写死、配置表、还是提示词输出？给出选择与理由；
- 开关放在哪里（配置中心 / 数据库开关 / 环境变量）？如何做到「不重启生效」与「可一键回滚」；
- 打开前先做**影子评估**：对历史抽取结果离线计算「若阈值为 0.80 / 0.85 / 0.90，各有多少条会从 PENDING 变为 AUTO_APPROVED，其中人工曾驳回多少条」。写一条 SQL 给出这三个数字；
- 用数据回答：阈值提高会减少误放行，但会增加多少人工复核量？

> 提示：`extract_result` 已有 `confidence`、`field_risk`、`review_status`、`model_version`，历史人工结论可用 `review_status='REJECTED'` 作为「AI 错了」的近似标签。注意这只是近似，报告里要说明偏差。

### 任务 C：复核链路与统计口径（小组，3 天）

1. 复核通过时，`ReviewService.approve` 做了什么？按顺序列出：解析技能 → 更新 `extract_result` → 补 `job_skill`。哪一步失败会导致「结果 APPROVED 但统计看不到」？
2. `reject` 只改状态与原因，不补 `job_skill`。那么一条「先 APPROVED、后想撤回」的结果，当前支持吗？如果不支持，需要什么字段或操作（提示：INV-06 版本留存）？
3. 验证 `stat_eligible` 生成列：直接 `UPDATE job_skill SET review_status='REJECTED'` 后，`stat_eligible` 是否立即为 0？统计视图是否立即排除？用事务隔离级别解释你观察到的现象。
4. 复核人能否是发起人？当前代码从哪里取复核人？如果系统允许自审，违反哪条业务要求（读 `spec.md` 三员分立与复核规则）？给出修复点。

### 任务 D：补审计与防覆盖（小组，3 天）

两个真实风险：

**D-1 审计缺失。** `ai-service` 目前没有写审计日志；复核通过/驳回只落在业务表。请设计：

- 审计事件字段：谁、何时、对哪条结果、原状态、新状态、原因、TraceId；
- 写审计的时机：业务事务内还是事务外？失败是否阻断复核？
- 审计只读如何保证（INV-02）：应用层不提供 update/delete，数据库账号只授 INSERT/SELECT；
- 给出接口契约（可复用 `system-service` 的审计入口）与失败补偿方案。

**D-2 重跑覆盖人工结论。** `ExtractTaskService.upsertJobSkill` 在冲突时更新 `review_status`、`confidence`、`model_version`。如果一条技能已被人工 APPROVED，重新抽取得到低置信度候选，会发生什么？请：

- 复现该场景（测试或手工 SQL）；
- 判断这违反哪条不变量（提示：INV-04 人工复核结论是否可被机器覆盖；INV-06 历史是否保留）；
- 给出修复方案：保留人工结论优先 / 只增版本不改状态 / 新结果进待复核队列，三选一并说明代价；
- 补一条回归测试，名字包含 `INV04`。

## 5. 交付物

```text
case-ai-005/
  decision-table.md        # 任务 A 的完整表 + 参数化测试
  shadow-eval.sql          # 任务 B 的三阈值影子评估
  shadow-report.md         # 数字、偏差说明、开关与回滚方案
  review-audit-design.md   # 任务 D-1 的字段、时机、契约、只读保证
  overwrite-repro.md       # 任务 D-2 的复现步骤、根因、修复与测试
  src/test/...             # 至少 1 个参数化测试 + 1 个复核集成测试
```

## 6. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| AC-AI1 | 决策表 7 行全部有测试，边界值 0.7999/0.8000 覆盖 | 测试报告 |
| AC-AI2 | 能解释「代码有自动生效分支但线上未触发」 | 报告引用 Worker 硬编码位置 |
| AC-AI3 | 三阈值影子评估有 SQL 与真实数字，偏差写明 | shadow-report |
| AC-AI4 | 复核通过后统计可见、驳回后统计不可见 | 查询 `v_eligible_job_skill` 前后对比 |
| AC-AI5 | 审计设计满足 INV-02，且给出失败不阻断/阻断的取舍 | review-audit-design |
| AC-AI6 | 重跑覆盖问题可复现，修复后有回归测试 | overwrite-repro + 测试 |
| AC-AI7 | 测试名含 `AC-07` / `AC-08` / `AC-09` / `INV-04` | 代码审查 |

## 7. 讨论与追问

1. **置信度 0.80 是拍脑袋吗？** 它是工程默认值，不是校准结果。追问：如何用历史人工结论做校准（分桶准确率、混淆矩阵）？没有标注数据时怎么办？
2. **`modelVersion` 为空为什么不能自动生效？** 因为无法复现、无法归因。追问：如果模型供应商不返回版本号，系统应该拒绝抽取还是记录 `unknown`？两者对审计的影响。
3. **`AUTO_APPROVED` 与 `APPROVED` 在统计上是否等价？** 生成列把两者都算作可统计。追问：看板是否应该展示「自动生效占比」？这个指标能暴露什么风险？
4. **人工驳回后，同一候选再次被抽取出来怎么办？** 当前会重新进入 PENDING。追问：是否要记录「黑名单」或「已驳回指纹」？会不会误伤模型升级后的正确结果？
5. **审计日志写失败时，复核要不要回滚？** 两种立场：一致性优先（回滚）vs 可用性优先（降级 + 补偿）。追问：INV-02 要求「审计员访问也被记录」，如果审计系统宕机，业务是否应停止？

## 8. 拓展任务（选做）

- 给抽取结果增加「证据片段」：候选技能对应 JD 中的原句与字符偏移，复核时高亮显示；
- 设计 A/B：同一批岗位用两个提示词版本抽取，比较人工通过率与自动生效率；
- 把 `EligibilityPolicyTest` 扩展为属性测试（jqwik）：任意 confidence ∈ [0,1]、任意 risk，验证「KEY 未复核永不生效」。

## 9. 参考实现位置

- 决策策略：`backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/EligibilityPolicy.java`
- 策略测试：`backend/ai-service/src/test/java/cn/njuit/ai/domain/extract/EligibilityPolicyTest.java`
- 结果落库与阈值：`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractTaskService.java`
- Worker 硬编码风险等级：`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractWorker.java`
- 复核实现：`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ReviewService.java`
- 提示词版本与回放：`docs/prompts/ai-business-prompts.md`、`PromptReplayService`

> 提交要求：每个修复对应一条不变量；提交信息写「INV-04：重跑不得覆盖人工复核结论」，不要写「fix bug」。
