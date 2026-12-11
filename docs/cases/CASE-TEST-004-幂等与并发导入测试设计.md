# 案例 CASE-TEST-004：为幂等与并发写一套可重复的集成测试

| 项 | 值 |
|---|---|
| 案例编码 | CASE-TEST-004 |
| 适用课程 | SE301 软件测试（为主）；SE201 数据库原理（事务验证部分） |
| 关联知识点 | KP-05 事务与锁、KP-06 单元测试 |
| 资源类型 | LAB（上机实验，4 学时） |
| 对应需求 | REQ-01 多源数据导入、REQ-02 数据清洗与口径校验 |
| 对应验收 | AC-01 批次可追溯、AC-23 重复文件幂等、AC-24 隔离不统计、AC-25 覆盖双人复核 |
| 涉及不变量 | INV-01、INV-06、INV-07、INV-08、INV-09、INV-10 |
| 难度 | 中高 |
| 建议先修 | JUnit 5、AssertJ、Spring Boot Test、Docker 基础 |

---

## 1. 实验背景

`CASE-TX-003` 给出了幂等导入的设计。但「设计看起来对」和「测试能证明它对」是两件事。本实验只做一件事：**把导入链路的四条不变量，变成四条失败时会明确报错的自动化测试。**

测试的对象是真实代码与真实 MySQL，不是 mock。原因是这些缺陷只会在真实数据库约束、真实事务、真实并发下暴露：

- mock 掉 Mapper，唯一键根本不存在，重复插入不会抛异常；
- 用 H2 内存库，`ON DUPLICATE KEY`、生成列、`ENUM`、隔离级别行为都可能不同；
- 单线程顺序调用，永远测不出并发窗口。

## 2. 学习目标

1. 能把一条业务不变量（INV-08）翻译成「输入 + 操作 + 可观察断言」；
2. 能区分「断言返回值」与「断言数据库状态」，并说明为什么两者都要；
3. 能用 `CountDownLatch` 构造确定的并发时序，而不是靠 `sleep` 碰运气；
4. 能设计可重复的测试数据（固定 `fileHash`、固定 `sourceCode`），避免测试之间互相污染；
5. 能识别并修复不稳定测试（flaky test）的四个常见来源：共享状态、时间、并发、外部服务。

## 3. 测试矩阵（先填表，再写代码）

| 用例 ID | 场景 | Given | When | Then（可观察断言） | 追溯 |
|---|---|---|---|---|---|
| T-IMP-01 | 全新文件正常导入 | 已授权来源、10 行合法数据 | 调用 `importBatch` | 返回 `IMPORTED`；`import_batch` 1 行；`job_posting` 10 行；批次号非空 | AC-01 |
| T-IMP-02 | 同来源同文件重复提交 | 已成功导入一次 | 用同一 `fileHash` 再调一次 | 返回既有 `batchId`；两表行数不变；提示含「既有批次」 | INV-08 / AC-23 |
| T-IMP-03 | 同内容不同来源 | 来源 A 已导入 | 用来源 B 提交相同内容 | 允许新建批次（幂等键含 `source_id`） | INV-08 |
| T-IMP-04 | 未授权来源 | 来源状态 `SUSPENDED` | 调用 `importBatch` | 抛 `ImportRejectedException`；两张表零新增 | INV-07 / AC-02 |
| T-IMP-05 | 任一行非法 | 10 行中第 7 行企业名为空 | 调用 `importBatch` | 抛异常；`import_batch` 与 `job_posting` 均无新增 | 整批事务 |
| T-IMP-06 | 覆盖导入进入复核 | 库中已有同 dedupeKey 岗位 | 提交重叠数据 | 批次 `REVIEWING`；原 `job_posting` 字段不变；`import_overwrite_staging` 有 PENDING | INV-10 / AC-25 |
| T-IMP-07 | 复核驳回 | T-IMP-06 的暂存记录 | 调用 `apply(batchId, false, reviewerId)` | 暂存 `REJECTED`；原数据仍不变 | INV-10 |
| T-IMP-08 | 复核通过 | T-IMP-06 的暂存记录 | 调用 `apply(batchId, true, reviewerId)` | 原数据被更新；`record_version` 新增历史快照 | INV-06 / AC-06 |
| T-CON-01 | 并发同文件 | 两个线程、同一来源同一 hash | 同时调用 `importBatch` | 仅 1 个批次；另一线程拿既有批次；无异常逃逸 | INV-08 |
| T-CON-02 | 并发不同文件 | 两线程、同来源不同 hash | 同时调用 | 2 个批次，互不阻塞 | — |
| T-STA-01 | 隔离数据不统计 | 一个岗位 `job.data_status` 置 `PENDING_COMPLETE` | 查询 `v_eligible_job_skill` 与看板统计 | 该岗位的技能要求不出现，统计结果与隔离前相同 | INV-09 / AC-24 |

要求：上表不是「参考」，是交付物的一部分。每条用例必须能对应到一个测试方法，方法名包含用例 ID 与不变量编号，例如 `tImp02_sameSourceAndHashReturnsExistingBatch_INV08`。

## 4. 实验步骤

### 步骤 1：搭测试基座

参考项目已有做法（`backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`）：

```java
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class ImportIdempotencyIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36").asCompatibleSubstituteFor("mysql"))
            .withDatabaseName("data_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }
}
```

要点：

- 容器声明为 `static`，整个测试类只启动一次；
- 用 `@DynamicPropertySource` 注入连接串，不要依赖本机 3307 的演示库；
- 每个测试前清空业务表（按外键顺序 `DELETE` 或 `TRUNCATE`），不要依赖执行顺序；
- 不要用 `@Transactional` 包测试方法——导入服务自己会开事务，测试再包一层会改变可见性与锁行为。

### 步骤 2：写「数据库状态」断言

返回值只能证明「服务说自己成功了」。必须再查库：

```java
assertThat(jdbc.queryForObject(
        "SELECT COUNT(*) FROM import_batch WHERE source_id = ? AND file_hash = ?",
        Integer.class, sourceId, fileHash)).isEqualTo(1);

assertThat(jdbc.queryForObject(
        "SELECT COUNT(*) FROM job_posting WHERE batch_id = ?",
        Integer.class, batchId)).isEqualTo(10);

// 复核前原数据不变：记录关键字段快照再比较（job_posting 没有 updated_at）
long reviewerId = 99L;
Map<String, Object> before = jdbc.queryForMap(
        "SELECT salary_min, salary_max, status, batch_id FROM job_posting WHERE id = ?", postingId);
overwriteReviewService.apply(batchId, false, reviewerId);
Map<String, Object> after = jdbc.queryForMap(
        "SELECT salary_min, salary_max, status, batch_id FROM job_posting WHERE id = ?", postingId);
assertThat(after).isEqualTo(before);
```

### 步骤 3：写确定的并发测试

```java
@Test
void tCon01_concurrentSameFileCreatesSingleBatch_INV08() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    Callable<ImportOutcome> task = () -> {
        start.await();
        return service.importBatch(command(sourceId, fileHash));
    };

    Future<ImportOutcome> a = pool.submit(task);
    Future<ImportOutcome> b = pool.submit(task);
    start.countDown();

    ImportOutcome ra = a.get(10, TimeUnit.SECONDS);
    ImportOutcome rb = b.get(10, TimeUnit.SECONDS);
    assertThat(ra.batchId()).isEqualTo(rb.batchId());
    assertThat(countBatches(sourceId, fileHash)).isEqualTo(1);
}
```

常见错误：

- 用 `Thread.sleep(100)` 代替 `Latch`：CI 慢时必挂；
- 两个线程共用一个 `ImportCommand` 但它的 `rows()` 是可变集合：提前复制；
- 只断言「至少一个成功」：要断言「两个都拿到同一个 batchId，且库中只有一行」。

### 步骤 4：跑、失败、修

预期你会在 T-IMP-02 或 T-CON-01 上先失败。失败是实验的一部分，请记录：

1. 失败现象（异常栈 / 断言差异 / 行数）；
2. 根因（是代码 bug、测试 bug，还是环境差异）；
3. 修复方式；
4. 如何防止回归（新增哪条断言）。

### 步骤 5：稳定性验证

- 连续运行测试类 20 次（`mvn -Dtest=ImportIdempotencyIT test` 循环），统计失败次数；
- 记录单次耗时，识别慢在容器启动还是用例本身；
- 如果出现 flaky，按「共享状态 → 时间 → 并发 → 外部服务」顺序排查，不允许用 `@Disabled` 掩盖。

## 5. 交付物

```text
case-test-004/
  test-matrix.md            # 第 3 节表格，填完整
  ImportIdempotencyIT.java  # 至少 T-IMP-01..05、T-CON-01..02
  OverwriteReviewIT.java    # T-IMP-06..08
  stability-report.md       # 20 次运行结果、耗时、flaky 分析
  failure-notes.md          # 至少一次真实失败的根因记录
```

## 6. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| AC-TE1 | 测试矩阵的每条用例都有对应测试方法 | 方法名与矩阵 ID 一一对应 |
| AC-TE2 | 幂等用例同时断言返回值与数据库行数 | 代码审查 |
| AC-TE3 | 并发用例使用 `Latch`/屏障，连续 20 次稳定通过 | stability-report |
| AC-TE4 | 覆盖复核前后原数据快照一致 | 断言完整字段而非仅状态 |
| AC-TE5 | 测试使用独立容器，不依赖本机 3307 | 断网/改端口后仍可运行 |
| AC-TE6 | 至少记录一次真实失败与根因 | failure-notes 完整 |
| AC-TE7 | 测试名含 `INV-xx` / `AC-xx` | 代码审查 |

## 7. 讨论与追问

1. **为什么不直接用 H2？** 唯一键、生成列 `stat_eligible`、`ENUM`、`ON DUPLICATE KEY UPDATE`、隔离级别都可能不同。追问：如果团队坚持用 H2 做快速反馈，应该把它放在测试金字塔的哪一层？
2. **测试里要不要 mock `reviewGateway`？** 要测「复核单创建失败但批次已 REVIEWING」就需要 mock 返回 false；但幂等测试不应 mock，否则测不到真实约束。追问：同一个测试类混用 mock 与真实依赖，风险是什么？
3. **`SELECT COUNT(*)` 断言在并发下可靠吗？** 如果另一个测试没清理干净，会误判。追问：改用「按 batchId 精确计数」是否更好？为什么？
4. **覆盖复核的「原数据不变」怎么断言才完整？** 只比较 `salary_min/max` 可能不够（其他字段也可能被改）。追问：应该比较哪些字段？是否要比较版本表行数？
5. **20 次全过就代表稳定吗？** 统计上不够。追问：CI 上应该跑多少次、失败率阈值定多少、如何记录历史？

## 8. 拓展任务（选做）

- 用 Testcontainers 的固定端口与可复用容器（`withReuse(true)`）缩短反馈时间，并说明代价；
- 增加一个「数据库死锁」用例：两个事务交叉更新同一批岗位，验证重试策略；
- 把测试矩阵导出为 CSV，接入 CI 报告（每个用例的执行时长与结果）。

## 9. 参考实现位置

- 现有集成测试写法：`backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`
- 幂等单元测试：`backend/data-service/src/test/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicyTest.java`
- 覆盖复核实现：`backend/data-service/src/main/java/cn/njuit/data/application/ingest/OverwriteReviewService.java`
- 版本表与回滚：`db-design.md` 中 `record_version`、`import_overwrite_staging` 两节

> 提交要求：测试方法名引用 `AC-23` / `INV-08`，例如 `repeatedUploadReturnsExistingBatch_AC23_INV08`。
