# 案例 CASE-TX-003：批次导入的幂等设计与事务边界

| 项 | 值 |
|---|---|
| 案例编码 | CASE-TX-003 |
| 适用课程 | SE201 数据库原理（事务与锁）；软件工程综合实践（需求追溯） |
| 关联知识点 | KP-03 SQL 查询、KP-05 事务与锁 |
| 资源类型 | PROJECT（课程项目，2–3 人一组，2 周） |
| 对应需求 | REQ-01 多源数据导入、REQ-02 数据清洗与口径校验、REQ-03 来源追溯与版本更新 |
| 对应验收 | AC-23 重复文件幂等、AC-01 批次导入可追溯、AC-25 覆盖导入双人复核 |
| 涉及不变量 | INV-01 来源追溯、INV-06 版本留存、INV-07 来源准入、INV-08 导入幂等、INV-10 覆盖双人复核 |
| 难度 | 进阶 |
| 建议先修 | Spring `@Transactional`、数据库唯一约束、`DuplicateKeyException`、并发基础 |

> 本案例以项目真实的导入链路为蓝本：`IngestApplicationService.importBatch` 已在用，表上的唯一键 `uk_batch_source_hash (source_id, file_hash)` 已在用。你的任务不是「重写一遍」，而是**读懂它、证明它对、并补上它没有覆盖的边界**。

---

## 1. 业务背景

数据服务允许数据分析员上传 Excel 模板导入招聘数据。现实中的操作是混乱的：

- 网络超时，用户点两次「提交」；
- 同一份文件改了个文件名又传一次；
- 同一批数据由两个分析员同时上传；
- 新文件与库中已有岗位重叠，需要覆盖更新，但覆盖必须安全管理员复核。

任何一次处理不当，都会产生重复需求、脏统计，或者「复核还没通过，旧数据已经被改掉」的严重事故。系统用四个机制应对：

| 机制 | 位置 | 解决什么 |
|---|---|---|
| 来源准入 | `SourceAuthorizationPolicy` | 未登记/过期的来源整批拒绝（INV-07） |
| 文件指纹幂等 | 唯一键 + `ImportIdempotencyPolicy` | 同一来源同一文件只入库一次（INV-08） |
| 整批事务 | `@Transactional` + 先校验后写入 | 任一行失败，整批不落库 |
| 覆盖复核 | `OverwriteReviewService` + 复核单 | 复核通过前原数据不变（INV-10） |

## 2. 学习目标

1. 能画出一次导入的完整状态机，并指出每个状态的进入条件与退出条件；
2. 能解释「先查再插」为什么在并发下不可靠，唯一键 + 异常兜底如何补上这个窗口；
3. 能判断事务边界应该包住哪些步骤，以及哪些步骤**必须**在事务外（例如调用外部复核服务）；
4. 能设计覆盖导入的「暂存—复核—生效」流程，并证明复核前旧数据确实没变；
5. 能用测试证明以上四条，而不是靠代码阅读「觉得对」。

## 3. 现状：真实代码的关键路径

简化后的核心逻辑（保留语义，去掉了日志与构造细节）：

```java
@Transactional
public ImportOutcome importBatch(ImportCommand command) {
    // 1. 来源存在性与准入（INV-07）
    SourceRecord record = dataSourceMapper.findByCode(command.sourceCode());
    AuthorizationDecision decision = authorizationPolicy.evaluate(toDomain(record), LocalDate.now());
    if (!decision.allowed()) {
        throw new ImportRejectedException(decision.errorCode(), "来源未通过准入校验：" + decision.denial());
    }

    // 2. 先校验全部行，任一行失败直接抛异常，整批回滚
    List<String> errors = validate(command.rows());
    if (!errors.isEmpty()) {
        throw new ImportRejectedException(ErrorCode.INVALID_ARGUMENT, "数据校验未通过，整批未入库：" + ...);
    }

    // 3. 先插批次，用唯一键兜住并发重复（INV-08）
    ImportBatchRecord batch = new ImportBatchRecord();
    batch.setStatus("VALIDATING");
    try {
        importBatchMapper.insert(batch);           // uk_batch_source_hash
    } catch (DuplicateKeyException duplicate) {
        ImportBatchRecord existing = importBatchMapper.findBySourceAndHash(
                record.getId(), command.fileHash());
        if (existing == null
                || idempotencyPolicy.decide(existing.getId(), record.getSourceCode(),
                        command.fileHash()) != ImportIdempotencyPolicy.Decision.REUSE) {
            throw duplicate;
        }
        return new ImportOutcome(existing.getId(), existing.getBatchNo(), existing.getStatus(), ...);
    }

    // 4. 命中既有岗位 → 进入覆盖复核暂存，不改原数据（INV-10）
    List<OverwriteCandidate> candidates = collectOverwrites(command, record);
    if (!candidates.isEmpty()) {
        overwriteReviewService.capture(batch.getId(), candidates);
        importBatchMapper.updateResult(batch.getId(), "REVIEWING", 0, 0, "覆盖导入待复核（INV-10）");
        reviewGateway.requestReview(batch.getId(), command.operatorId(), candidates.size());
        return new ImportOutcome(batch.getId(), batch.getBatchNo(), "REVIEWING", 0, 0, notes);
    }

    // 5. 逐行写入，最后把批次置为 IMPORTED
    for (ImportRow row : command.rows()) {
        insertRow(command, record, batch.getId(), row, Timestamp.valueOf(now));
    }
    importBatchMapper.updateResult(batch.getId(), "IMPORTED", command.rows().size(), 0, null);
    return new ImportOutcome(batch.getId(), batch.getBatchNo(), "IMPORTED", ...);
}
```

批次状态：`VALIDATING → IMPORTED`、`VALIDATING → REVIEWING → IMPORTED`、异常时整批回滚（无残留行）、复核驳回时 `REJECTED`。

## 4. 任务

### 任务 A：状态机与时序图（个人，1 天）

用 Mermaid 或手绘，画出以下三条路径，并标注每条边的触发条件、事务边界、是否写审计：

1. 全新文件、全部行合法 → `IMPORTED`；
2. 同一来源同一 `file_hash` 重复提交 → 返回既有批次，不新增任何行；
3. 文件与库中岗位重叠 → `REVIEWING`，复核通过 / 驳回两条分支。

状态图必须能回答：`REVIEWING` 的批次能不能再次上传同一文件？被驳回的批次能否重试？重试算新批次还是复用旧批次？

### 任务 B：证明幂等（个人，2 天）

编写集成测试（参考 `DatasetImportTest` 的 Testcontainers 方式），至少覆盖：

| 测试 | 输入 | 期望 |
|---|---|---|
| `sameSourceAndHashReturnsExistingBatch_INV08` | 同一 `sourceCode` + 同一 `fileHash` 连续调用两次 | 第二次返回第一次的 `batchId`，`job_posting` 行数不变，无第二行 `import_batch` |
| `sameHashDifferentSourceIsAllowed` | 相同文件内容，不同来源 | 允许创建新批次（幂等键包含 `source_id`） |
| `concurrentSameFileOnlyOneBatch` | 两线程同时提交同一文件 | `COUNT(import_batch WHERE source_id=? AND file_hash=?)=1`，另一线程拿到既有批次 |
| `invalidRowRollsBackWholeBatch` | 10 行数据，第 7 行缺企业名 | 抛 `ImportRejectedException`，`import_batch` 与 `job_posting` 均无新增 |
| `overwriteLeavesOriginalUntouched_INV10` | 提交与库中 dedupeKey 相同的岗位 | 批次 `REVIEWING`，原 `job_posting` 字段不变；`import_overwrite_staging` 有 PENDING 记录 |

并发测试要求：不要用 `Thread.sleep` 制造时序，用 `CountDownLatch` 让两个线程在提交前对齐，否则测试是概率性的。

### 任务 C：事务边界评审（小组，2 天）

回答并写入报告：

1. `reviewGateway.requestReview(...)` 是一次 HTTP 调用。它被放在 `@Transactional` 方法内部，如果调用成功但随后事务回滚，会发生什么？给出两种修复方案（本地消息表 / 事务外调用）并比较。
2. 逐行 `insertRow` 放在一个事务里，10,000 行时事务会持续多久？会持有哪些锁？如果产品要求「部分成功」，事务边界应该怎么改？这与 INV-08「整批幂等」是否冲突？
3. 重复提交命中 `DuplicateKeyException` 后，代码又执行了 `findBySourceAndHash`。在 READ COMMITTED 下，另一个事务尚未提交时，这个查询可能查不到——分析这个窗口，并说明唯一键最终如何兜底。
4. `import_batch` 的 `status` 从 `VALIDATING` 改为 `IMPORTED` 与明细写入在同一事务中，这保证了什么？如果批次状态更新失败，明细会怎样？

### 任务 D：补一个当前实现没覆盖的边界（小组，3 天）

从下面选一个，给出设计 + 实现 + 测试：

- **同文件不同内容**（文件名相同、hash 不同）：当前会新建批次。这合理吗？是否需要提示「疑似覆盖同一份数据」并要求确认？
- **超大文件**：5 万行时事务与内存如何控制？给出分批 + 断点续传方案，但保持「对外一次提交只产生一个批次」。
- **删除后重传**：`import_batch.status` 有 `ROLLED_BACK` 枚举，但当前没有回滚接口。假设你实现了回滚，同一文件再次上传应复用还是新建？给出理由并实现。

## 5. 预期产出

```text
case-tx-003/
  design.md            # 状态机、时序图、事务边界分析、任务 C 的四个回答
  ImportIdempotencyIT.java
  OverwriteReviewIT.java
  concurrency-test.md  # 并发测试设计说明（锁、隔离级别、为什么不用 sleep）
  boundary.md          # 任务 D 的方案与测试
```

## 6. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| AC-T1 | 状态机覆盖三条路径，状态与代码一致 | 对照 `ImportBatchRecord` 状态值与 `importBatch` 分支 |
| AC-T2 | 重复提交返回既有批次且零新增 | 集成测试 + 表行数断言 |
| AC-T3 | 并发同文件只产生一个批次 | 两线程测试稳定通过（重复运行 20 次） |
| AC-T4 | 任一行非法时整批回滚 | 断言两张表均无新增 |
| AC-T5 | 覆盖导入复核前原数据不变 | 对比复核前后 `job_posting` 快照 |
| AC-T6 | 能指出 `requestReview` 在事务内的问题并给出方案 | 报告任务 C-1 |
| AC-T7 | 测试名引用 `INV-08` / `INV-10`，可追溯到验收项 | 代码审查 |

## 7. 讨论与追问

1. **「先查再插」为什么不够？** 两个请求同时查不到，然后都插入。追问：加分布式锁行不行？和唯一键相比，锁的代价是什么？
2. **唯一键是 `(source_id, file_hash)`，不是 `(file_hash)`。** 为什么？如果两个来源恰好上传了同一份文件，应该合并吗？这涉及「来源」是不是数据身份的一部分。
3. **幂等返回既有批次时，HTTP 状态码应该是 200 还是 409？** 项目选择返回成功语义（复用），请从「用户重试」角度论证；如果选择 409，前端要怎么处理？
4. **复核单创建失败但批次已进入 `REVIEWING`**：当前实现会返回提示让用户重试。这个批次会不会永远卡住？需要什么补偿任务？
5. **`@Transactional` 默认回滚条件是 `RuntimeException`。** 如果校验抛的是受检异常，会发生什么？请检查 `ImportRejectedException` 的继承关系并解释。

## 8. 拓展任务（选做）

- 用 `SELECT ... FOR UPDATE` 或乐观锁实现「同一来源串行导入」，与唯一键方案对比吞吐；
- 给 `import_batch` 增加「重试次数」与「最后错误」字段，设计重试策略（指数退避、最大次数）；
- 把覆盖复核接到真实复核单服务（`system-service`），验证跨服务失败时的一致性。

## 9. 参考实现位置

- 导入主流程：`backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`
- 幂等策略：`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicy.java`
- 覆盖复核：`backend/data-service/src/main/java/cn/njuit/data/application/ingest/OverwriteReviewService.java`
- 唯一键迁移：`backend/data-service/src/main/resources/db/migration/V2__skill_analysis_proposal.sql`（`uk_batch_source_hash`）
- 参考测试：`backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`

> 提交要求：每个测试方法名以 `_INV08` / `_INV10` 结尾；提交信息写清「本次解决哪个不变量」。
