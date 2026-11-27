# Plan: 001 — 合规数据采集与入库

> 生成方式：`sdd-plan` Step 2 结构手工执行。本机安装的 sdd-plan 技能只有 `SKILL.md`，其引用的 `lib/templates/plan.md`、`lib/instructions/*`、`resolve-spec-paths.py` 均不存在，因此没有模板可套用，也没有 `/sdd:specify` 可先跑——`specs/` 与 `.sdd/` 由本次手工建立。

## Feature

来源登记与授权准入、批次导入（模板文件 + 接口 JSON）、校验清洗去重、来源追溯与版本留存，形成「合法来源 → 可核验入库 → 可溯源」的闭环（对应 spec 切片 `001-data-ingestion`，AC-01..06）。

## Approach

- **在模块化单体的 `ingest` 包内做垂直切片**：Controller → `IngestApplicationService` → 领域服务（`SourceAuthorizationPolicy`、`ImportValidationService`）→ MyBatis。不拆独立导入服务，单校规模下拆分只增加部署与事务复杂度。
- **批次是事务原子单位**：提交落 `import_batch`（待校验）→ 校验结果落 `quality_issue` → 确认入库在同一事务内写主数据并追加 `record_version`。任一步失败整批回滚，错误逐条返回。
- **去重键显式化**：岗位 `(enterprise_id, norm_name)`、招聘需求 `(source_id, external_id)`、技能 `skill_name`（经 `skill_alias` 归并）。命中即合并，旧版本进 `record_version`，当前版本由 `valid_to IS NULL` 唯一确定。
- **导入方式**：首版只做模板文件（CSV/XLSX）与接口 JSON 两条通道；采集器后续以 `CollectorAdapter` 端口接入，不在本切片。
- **备选与否决**：独立导入微服务（否，YAGNI）；RocketMQ 异步导入（否，单批 ≤10 万条、同步事务足够）；JPA 自动映射（否，多表 join 与生成列需显式 SQL）。

## Technical Context

- Java 8（`javax.*`，禁 records / var / 虚拟线程 / `List.of`），Spring Boot 2.7.18，MyBatis 3.5.13。
- MySQL 8.0 / InnoDB / utf8mb4；Flyway 9 管理迁移；EasyExcel 3.3.5 解析 XLSX；Jackson 序列化。
- 测试：JUnit 5 + `@SpringBootTest` + Testcontainers 1.19（MySQL 8.0 容器）。
- 前端：Vue 3.4 + Vite 5 + Pinia + Axios；接口统一 `/api/v1`。
- 部署：Docker Compose（mysql、app、nginx），Nginx 托管前端并反代 `/api`。
- 新增运行时依赖：EasyExcel（仅解析，不引入 POI 直用）、Testcontainers（仅测试作用域）。

## Data Model

沿用 `db-design.md`，本切片不新增表：

| 表 | 编号 | 用途 |
|---|---|---|
| `data_source` | TABLE-01 | 来源登记、授权状态、合规说明、失效时间 |
| `import_batch` | TABLE-02 | 批次号、来源、文件/接口方式、状态、错误数 |
| `quality_issue` | TABLE-10 | 逐行错误与缺失标记（校验明细） |
| `record_version` | TABLE-09 | 多态版本快照（无外键，应用层写、巡检兜底） |
| `enterprise` / `job` / `job_posting` / `skill` / `skill_alias` / `job_skill` | TABLE-03..08 | 本切片的落库目标 |

关键约束：`data_source.authorized = 1` 才能建批次（INV-07）；`job_skill.stat_eligible` 为生成列（INV-04）；`record_version` 只追加（INV-06）。

## Flow

```mermaid
sequenceDiagram
    participant FE as 前端导入页
    participant API as ImportController
    participant SVC as IngestApplicationService
    participant POL as SourceAuthorizationPolicy
    participant VAL as ImportValidationService
    participant DB as MySQL

    FE->>API: POST /api/v1/imports (sourceId, file)
    API->>SVC: submit(command)
    SVC->>POL: assertAuthorized(sourceId)
    alt 未授权
        POL-->>SVC: throw SOURCE_NOT_AUTHORIZED
        SVC-->>API: 422
        API-->>FE: 错误码 + 提示
    else 已授权
        SVC->>DB: insert import_batch(待校验)
        SVC->>VAL: validate(rows)
        VAL->>DB: insert quality_issue(逐行错误/缺失)
        FE->>API: POST /api/v1/imports/{id}/confirm
        API->>SVC: confirm(batchId)
        SVC->>DB: 事务内写主数据 + record_version
        SVC-->>API: 200 批次结果
    end
```

## Files

### Create

| # | 文件 | 职责 |
|---|---|---|
| 1 | `backend/pom.xml` | 依赖与 Java 8 编译配置 |
| 2 | `backend/src/main/java/cn/njuit/industry/IndustryApplication.java` | 启动类 |
| 3 | `backend/src/main/java/cn/njuit/industry/domain/ingest/DataSource.java` | 来源实体 |
| 4 | `backend/src/main/java/cn/njuit/industry/domain/ingest/ImportBatch.java` | 批次实体 |
| 5 | `backend/src/main/java/cn/njuit/industry/domain/ingest/BatchStatus.java` | 批次状态枚举 |
| 6 | `backend/src/main/java/cn/njuit/industry/domain/ingest/SourceAuthorizationPolicy.java` | INV-07 准入判定 |
| 7 | `backend/src/main/java/cn/njuit/industry/domain/ingest/ImportValidationService.java` | 口径校验、去重、缺失标记 |
| 8 | `backend/src/main/java/cn/njuit/industry/domain/ingest/port/DataSourceRepository.java` | 来源仓储端口 |
| 9 | `backend/src/main/java/cn/njuit/industry/domain/ingest/port/ImportBatchRepository.java` | 批次仓储端口 |
| 10 | `backend/src/main/java/cn/njuit/industry/application/ingest/IngestApplicationService.java` | 用例编排与事务边界 |
| 11 | `backend/src/main/java/cn/njuit/industry/infrastructure/persistence/DataSourceMapper.java` | MyBatis 映射 |
| 12 | `backend/src/main/resources/mapper/DataSourceMapper.xml` | 来源 SQL |
| 13 | `backend/src/main/java/cn/njuit/industry/infrastructure/persistence/ImportBatchMapper.java` | MyBatis 映射 |
| 14 | `backend/src/main/resources/mapper/ImportBatchMapper.xml` | 批次与明细 SQL |
| 15 | `backend/src/main/java/cn/njuit/industry/interfaces/web/SourceController.java` | 来源 CRUD 接口 |
| 16 | `backend/src/main/java/cn/njuit/industry/interfaces/web/ImportController.java` | 导入与确认接口 |
| 17 | `backend/src/main/java/cn/njuit/industry/interfaces/web/dto/SourceView.java` | 来源视图 |
| 18 | `backend/src/main/java/cn/njuit/industry/interfaces/web/dto/BatchView.java` | 批次视图（含错误明细） |
| 19 | `backend/src/main/java/cn/njuit/industry/interfaces/web/assembler/IngestAssembler.java` | DTO 组装 |
| 20 | `backend/src/main/resources/application.yml` | 数据源、Flyway、Jackson 配置 |
| 21 | `backend/src/main/resources/db/migration/V1__ingest.sql` | TABLE-01/02/09/10 建表 |
| 22 | `backend/src/test/java/cn/njuit/industry/ingest/ImportAuthorizationTest.java` | AC-02 未授权拒绝 |
| 23 | `backend/src/test/java/cn/njuit/industry/ingest/BatchTraceabilityTest.java` | AC-01 批次可追溯 |
| 24 | `backend/src/test/java/cn/njuit/industry/ingest/DedupMergeTest.java` | AC-03 重复合并 |
| 25 | `backend/src/test/java/cn/njuit/industry/ingest/SourceTraceQueryTest.java` | AC-05/06 溯源与留痕 |
| 26 | `frontend/package.json` | 依赖与脚本 |
| 27 | `frontend/vite.config.ts` | 构建与 `/api` 代理 |
| 28 | `frontend/src/main.ts` | 应用入口 |
| 29 | `frontend/src/router/index.ts` | 路由（导入列表/详情/来源） |
| 30 | `frontend/src/api/client.ts` | Axios 封装与错误码处理 |
| 31 | `frontend/src/types/api.ts` | 接口类型 |
| 32 | `frontend/src/stores/import.ts` | 导入状态 |
| 33 | `frontend/src/views/ImportListView.vue` | 批次列表与上传 |
| 34 | `frontend/src/views/ImportDetailView.vue` | 校验结果与确认入库 |
| 35 | `frontend/src/views/SourceListView.vue` | 来源授权维护 |
| 36 | `deploy/docker-compose.yml` | mysql / app / nginx |
| 37 | `deploy/nginx.conf` | 静态托管与反代 |

### Modify

| # | 文件 | 变更 |
|---|---|---|
| 38 | `AGENTS.md` | 增加 `specs/` 切片工作区与 sdd 流程指针 |
| 39 | `plan.md` | 标注本切片与总方案 M1 的对应关系 |

## Risks

| 风险 | 影响 | 缓解 |
|---|---|---|
| 来源授权边界不清（TBD-01 未决） | 切片可能按错误口径实现准入 | `SourceAuthorizationPolicy` 单点实现，后续只改这一处 |
| XLSX 大批量解析 OOM | 导入失败或服务不可用 | 流式读取 + 单批行数上限 + 拒绝超限而非截断 |
| 去重键选错导致误合并 | 数据失真且难回滚 | 合并只追加版本，提供按批次回退；键在 spec 中固化 |
| 事务过大导致锁等待 | 入库超时 | 分批提交 + 单批上限；确认入库限流 |
| 前后端错误码不一致 | 页面提示错误 | 错误码集中定义，前端按码映射文案 |
