# tasks.md — 任务拆解

| 项 | 内容 |
|---|---|
| 项目 | 产业数据库与人才需求预测系统 |
| 版本 | v0.7（2026-12-11，知识点自由新增与联动 AC-29 已交付） |
| 状态 | 全部完成（T001–T084；B1 已裁决：按实现拆全量） |
| 输入 | `spec.md` v0.7、`plan.md` v0.6、`db-design.md` v0.4、`constitution.md`、`AGENTS.md`、`docs/api-contract.md`、`docs/prompts/ai-business-prompts.md` |
| 执行 | 用 `code-execute` 按 `TASK_ID` 区间执行（如 `T001–T011`） |

## 0. 前置预检报告

| 项 | 结论 |
|---|---|
| 数据规模 | 首期 13,464 条（智联招聘数据库 2024：13,464 行 × 19 列，2024-03-28～09-29；企业 1,931、岗位 8,769）；预测深度 1–2 年年度 |
| 一致性 | spec 29 条 AC 与 plan §5 的 28 条映射一一对应（AC-29 为本轮新增，plan 待补行）；38 张表覆盖 5 个服务与 4 个 schema，无孤儿表；plan 与 db-design 无冲突。**B1 已裁决**：首版含实现，`spec.md` ASM-01 已改为「已裁决」 |
| 技术栈 | Java 8、Spring Boot 2.7.18、Spring Cloud Alibaba 2021.0.5.0、OpenFeign、Nacos 2.2.x、XXL-Job 2.4（首版不引 MQ，异步走 DB 任务表）、MyBatis 3.5.13、MySQL 8.0/InnoDB/utf8mb4、Flyway 9、EasyExcel 3.3.5、Testcontainers 1.19；Vue 3.4、TypeScript 5.3、Vite 5、Pinia 2、Node 18 |
| 工作目录 | 项目根目录 `F:\dsh\AI实训`；下文文件路径均相对该目录 |
| 前后端边界 | 后端 `backend/` 多模块（`common`、`gateway`、`system-service`、`data-service`、`ai-service`、`curriculum-service`、`contract-test`），Java 包根 `cn.njuit.<svc>`；前端 `frontend/`；共享契约 `docs/api/contract.json`；前端 Mock 目录暂定 `frontend/src/mocks/`（**待确认**） |
| 数据库落地 | 每服务自带迁移：`backend/<svc>-service/src/main/resources/db/migration/`；按 schema 拆 V1–V6（V1 data 01–05、V2 data 06–10/13–14/27–30/38、V3 ai 11–12/15–20、V4 curriculum 21–26、V5 system 31–36、V6 system 37）；角色/权限初始种子数据 db-design 未覆盖（**待确认**，见 §10） |

## 1. 阶段与里程碑

| Phase | 内容 | 里程碑 |
|---|---|---|
| 1 | 多模块骨架、6 个迁移、公共约束 | M1 基座 |
| 2 | 领域模型与规则测试 | M1–M2 |
| 3 | 应用层与后端主链路（含服务间调用） | M2–M5 后端部分 |
| 4 | 前端 API 层与 Store | 各页面前置 |
| 5 | 前端页面与交互 | M2–M5 前端部分 |
| 6 | 联调、权限、契约补强 | M4–M6 收口 |
| 7 | E2E、可观测性、发布检查 | M6 发布前 |

## 2. Phase 1 — 基础骨架与公共约束

- [x] **T001** `[ARCH-D1]` `[Phase 1]` `[Size: S]` `[非TDD]` 建立后端父 POM（多模块聚合）与 Java 8 编译基线，统一声明依赖版本。
  - **文件**：`backend/pom.xml`
  - **依赖**：无
  - **验证**：`mvn -q -N validate` 退出码 0；`mvn -q -N help:evaluate -Dexpression=project.packaging -q -DforceStdout` 输出 `pom`；`mvn -q -N help:evaluate -Dexpression=maven.compiler.source -q -DforceStdout` 输出 `1.8`
  - **完成判据**：modules 含 `common`、`gateway`、`system-service`、`data-service`、`ai-service`、`curriculum-service`、`contract-test`；dependencyManagement 固定 Boot 2.7.18、SCA 2021.0.5.0、MyBatis 3.5.13、Flyway 9、EasyExcel 3.3.5、Testcontainers 1.19，与 `constitution.md` 技术基线逐项一致
  - **来源**：`plan.md#2 服务划分`、`constitution.md#技术基线`

- [x] **T002** `[ARCH-D1]` `[Phase 1]` `[Size: M]` `[非TDD]` 建立 `common` 公共模块：统一响应、错误码、TraceId、审计客户端接口、幂等注解、通用值对象。
  - **文件**：`backend/common/pom.xml`、`backend/common/src/main/java/cn/njuit/common/web/ApiResponse.java`、`backend/common/src/main/java/cn/njuit/common/web/ErrorCode.java`、`backend/common/src/main/java/cn/njuit/common/web/GlobalExceptionHandler.java`、`backend/common/src/main/java/cn/njuit/common/web/TraceIdFilter.java`、`backend/common/src/main/java/cn/njuit/common/audit/AuditClient.java`、`backend/common/src/main/java/cn/njuit/common/idempotency/Idempotent.java`、`backend/common/src/main/java/cn/njuit/common/domain/RegionCode.java`
  - **依赖**：T001
  - **验证**：`mvn -q -pl common -am test` 通过；构造不存在路径请求，错误体为 `{code,message,data,traceId}`；请求未带 `X-Trace-Id` 时自动生成并在响应头回写
  - **完成判据**：5 项能力可被 5 个服务复用；`common` 不依赖任何业务服务模块
  - **来源**：`plan.md#2 服务划分`、`docs/api-contract.md#3 错误码`

- [x] **T003** `[ARCH-D1]` `[Phase 1]` `[Size: M]` `[非TDD]` 建立 `gateway` 骨架：路由、JWT 验签、TraceId 透传、限流。
  - **文件**：`backend/gateway/pom.xml`、`backend/gateway/src/main/java/cn/njuit/gateway/GatewayApplication.java`、`backend/gateway/src/main/java/cn/njuit/gateway/config/RouteConfig.java`、`backend/gateway/src/main/java/cn/njuit/gateway/filter/JwtAuthFilter.java`、`backend/gateway/src/main/java/cn/njuit/gateway/filter/TraceIdRelayFilter.java`、`backend/gateway/src/main/resources/application.yml`
  - **依赖**：T002
  - **验证**：8080 启动且 `/actuator/health` 为 `UP`；无 token 访问 `/api/v1/records` 返回 401 统一错误体；带 token 时转发至 `data-service` 且 `X-Trace-Id` 原样透传
  - **完成判据**：路由前缀与 `docs/api-contract.md#1` 一致（`/records`、`/skills`、`/sources`、`/batches`、`/stats`、`/proposals`→data；`/extract`、`/forecast`、`/alerts`→ai；`/courses`、`/cases`→curriculum；`/auth`、`/users`、`/audit`、`/reviews`→system）
  - **来源**：`plan.md#2 服务划分`、`docs/api-contract.md#1`

- [x] **T004** `[ARCH-D2]` `[TABLE-01]`–`[TABLE-05]` `[Phase 1]` `[Size: M]` `[非TDD]` 编写 `data-service` V1 迁移：数据源、批次、企业、岗位、招聘需求。
  - **文件**：`backend/data-service/src/main/resources/db/migration/V1__source_masterdata.sql`
  - **依赖**：T001
  - **验证**：`data_db` 空库执行迁移成功；缺 `source_id` 的企业被 `CONSTRAINT-03` 拒绝；重复 `source_code` 被 `CONSTRAINT-14` 拒绝；`INDEX-01`–`INDEX-09` 存在
  - **完成判据**：5 张表与 `db-design.md#TABLE-01..05` 逐字段一致，含批次 `file_hash` 列（INV-08）
  - **来源**：`db-design.md#TABLE-01..05`、`db-design.md#4.1`

- [x] **T005** `[ARCH-D2]` `[TABLE-06]`–`[TABLE-10]`、`[TABLE-13]`–`[TABLE-14]`、`[TABLE-27]`–`[TABLE-30]` `[Phase 1]` `[Size: M]` `[非TDD]` 编写 `data-service` V2 迁移：技能、别名、岗位技能要求、版本、质量问题、统计快照/结果、调整建议与依据/评审/项目。
  - **文件**：`backend/data-service/src/main/resources/db/migration/V2__skill_analysis_proposal.sql`
  - **依赖**：T004
  - **验证**：迁移成功；`job_skill.stat_eligible` 为生成列且随 `review_status` 变化；`CONSTRAINT-17/18/26` 生效
  - **完成判据**：13 张表与 `db-design.md` 对应章节一致；`import_batch(source_id, file_hash)` 唯一键就位（INV-08）
  - **来源**：`db-design.md#6.1`、`db-design.md#4.1`

- [x] **T006** `[ARCH-D2]` `[TABLE-11]`–`[TABLE-12]`、`[TABLE-15]`–`[TABLE-20]` `[Phase 1]` `[Size: M]` `[非TDD]` 编写 `ai-service` V3 迁移：抽取任务/结果、预测模型/快照/输入序列/结果/预警/评估。
  - **文件**：`backend/ai-service/src/main/resources/db/migration/V3__extract_forecast.sql`
  - **依赖**：T001
  - **验证**：迁移成功；`CONSTRAINT-24` 拒绝 `value` 超出区间；`CONSTRAINT-25` 拒绝 `horizon_years=0`
  - **完成判据**：8 张表与 `db-design.md` 一致；跨 schema 引用列不建外键
  - **来源**：`db-design.md#6.1`、`db-design.md#4.1`

- [x] **T007** `[ARCH-D2]` `[TABLE-21]`–`[TABLE-26]` `[Phase 1]` `[Size: M]` `[非TDD]` 编写 `curriculum-service` V4 迁移：课程、知识点、课程-知识点、技能-知识点、案例资源及关联。
  - **文件**：`backend/curriculum-service/src/main/resources/db/migration/V4__curriculum.sql`
  - **依赖**：T001
  - **验证**：迁移成功；`CONSTRAINT-11` 外键生效；`INDEX-38` 按待确认不创建（TBD-04）
  - **完成判据**：6 张表与 `db-design.md` 一致
  - **来源**：`db-design.md#6.1`、`db-design.md#4.1`

- [x] **T008** `[ARCH-D2]` `[TABLE-31]`–`[TABLE-37]` `[Phase 1]` `[Size: M]` 编写 `system-service` V5/V6 迁移与全库迁移校验测试（Testcontainers 起 4 个 schema）。
  - **文件**：`backend/system-service/src/main/resources/db/migration/V5__system_core.sql`、`backend/system-service/src/main/resources/db/migration/V6__review_request.sql`、`backend/system-service/src/test/java/cn/njuit/system/migration/MigrationConstraintTest.java`（实现落在 system-service，因测试依赖 Flyway 与 Testcontainers，common 模块不引入这两项；V5 文件名取 `system_core`，内容含角色与审计两部分）
  - **依赖**：T004–T007
  - **验证**：4 个 schema 全量重放成功；对 `audit_log` UPDATE/DELETE 被 `CONSTRAINT-28` 以 SQLSTATE 45000 拒绝；`record_version` 改删被 `CONSTRAINT-29` 拒绝；`ck_review_not_self`（CONSTRAINT-33）拒绝发起人自审
  - **完成判据**：38 张表全部被断言存在；触发器与复核约束各有反例断言
  - **来源**：`db-design.md#7 完整性约束`、`plan.md#5 测试与验收`

- [x] **T009** `[ARCH-D1]` `[Phase 1]` `[Size: S]` `[非TDD]` 建立前端脚手架（依赖、构建、路由、入口、Axios 客户端骨架）。
  - **文件**：`frontend/package.json`、`frontend/vite.config.ts`、`frontend/tsconfig.json`、`frontend/src/main.ts`、`frontend/src/router/index.ts`、`frontend/src/api/client.ts`
  - **依赖**：无 `[P]`
  - **验证**：`pnpm install && pnpm build` 通过；`/api` 代理指向 gateway 8080
  - **完成判据**：构建产物生成，路由骨架可访问，`VITE_API_BASE_URL` 缺省时报错
  - **来源**：`plan.md#3 前后端边界`、`docs/api-contract.md#1`

## 3. Phase 2 — 领域模型与领域测试

- [x] **T010** `[AC-02]` `[Phase 2]` `[Size: S]` 编写来源授权准入规则的单元测试（已授权/未授权/授权过期/失效）。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/domain/ingest/SourceAuthorizationPolicyTest.java`
  - **依赖**：T002
  - **验证**：4 条用例各自断言拒绝/放行与错误码 `SOURCE_NOT_AUTHORIZED`
  - **完成判据**：覆盖 AC-02 的「不产生正式数据」前置条件（策略返回拒绝原因）
  - **来源**：`spec.md#REQ-01, AC-02`、`plan.md#4 事务`

- [x] **T011** `[AC-02]` `[Phase 2]` `[Size: S]` 实现 `SourceAuthorizationPolicy` 通过 T010。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/SourceAuthorizationPolicy.java`、`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/DataSource.java`
  - **依赖**：T010
  - **验证**：`mvn -q -Dtest=SourceAuthorizationPolicyTest test` 通过
  - **完成判据**：策略为纯领域类，不依赖 Spring/JDBC；判定输入仅为来源状态与有效期
  - **来源**：`spec.md#AC-02`、`plan.md#2 依赖规则`

- [x] **T012** `[AC-03]` `[AC-04]` `[Phase 2]` `[Size: S]` 编写去重键与缺失字段策略的单元测试（同源匹配、跨源不合并、技能要求缺失、文本过短）。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/domain/ingest/DedupAndMissingPolicyTest.java`
  - **依赖**：T002
  - **验证**：至少 5 条用例；断言去重键命中/未命中与「待补全」标记
  - **完成判据**：覆盖 AC-03 的合并判定与 AC-04 的排除统计标记
  - **来源**：`spec.md#REQ-02, AC-03, AC-04`、`db-design.md#TABLE-08`

- [x] **T013** `[AC-03]` `[AC-04]` `[Phase 2]` `[Size: M]` 实现 `DedupPolicy` 与 `MissingFieldPolicy` 通过 T012。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/DedupPolicy.java`、`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/MissingFieldPolicy.java`、`backend/data-service/src/main/java/cn/njuit/data/domain/masterdata/RecordMerger.java`
  - **依赖**：T012
  - **验证**：T012 全绿
  - **完成判据**：去重键与 `db-design.md#CONSTRAINT-16/18` 一致；合并只返回变更集，不直接落库
  - **来源**：`spec.md#AC-03, AC-04`、`db-design.md#INDEX-07/13`

- [x] **T014** `[AC-07]` `[AC-09]` `[Phase 2]` `[Size: S]` 编写字段分级与生效策略测试（关键字段未复核、低风险达阈值、低风险未达阈值、人工复核优先于置信度）。
  - **文件**：`backend/ai-service/src/test/java/cn/njuit/ai/domain/extract/EligibilityPolicyTest.java`
  - **依赖**：T002
  - **验证**：表驱动 5 条用例，断言 `stat_eligible` 真值
  - **完成判据**：覆盖 AC-07 分级输出与 AC-09 置信度/模型版本记录要求
  - **来源**：`spec.md#REQ-04, AC-07, AC-09`、`db-design.md#CONSTRAINT-26`

- [x] **T015** `[AC-07]` `[AC-09]` `[Phase 2]` `[Size: M]` 实现 `FieldRiskClassifier` 与 `EligibilityPolicy` 通过 T014。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/FieldRiskClassifier.java`、`backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/EligibilityPolicy.java`、`backend/ai-service/src/main/java/cn/njuit/ai/domain/extract/RiskLevel.java`
  - **依赖**：T014
  - **验证**：T014 全绿
  - **完成判据**：分级清单从配置读取（TBD-05 未定），阈值来自配置（TBD-06）
  - **来源**：`spec.md#AC-07, AC-09`、`plan.md#1 B4/B5`

- [x] **T016** `[AC-13]` `[AC-14]` `[Phase 2]` `[Size: S]` 编写预测门禁与结果构造测试（样本充足、样本不足、区间包含点值、方法说明缺失）。
  - **文件**：`backend/ai-service/src/test/java/cn/njuit/ai/domain/forecast/ForecastGateTest.java`
  - **依赖**：T002
  - **验证**：断言样本不足时返回 `INSUFFICIENT_SAMPLE` 且不产出确定性数值
  - **完成判据**：覆盖 AC-13 输出完整性约束与 AC-14 数据不足处理
  - **来源**：`spec.md#REQ-07, AC-13, AC-14`、`db-design.md#CONSTRAINT-24`

- [x] **T017** `[AC-13]` `[AC-14]` `[Phase 2]` `[Size: M]` 实现 `ForecastGate` 与 `ForecastResultFactory` 通过 T016。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/ForecastGate.java`、`backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/ForecastResultFactory.java`、`backend/common/src/main/java/cn/njuit/common/domain/ForecastHorizon.java`
  - **依赖**：T016
  - **验证**：T016 全绿
  - **完成判据**：区间校验在构造时即触发（fail-fast），不依赖数据库 CHECK 兜底
  - **来源**：`spec.md#AC-13, AC-14`、`plan.md#4 Fail-Fast`

- [x] **T018** `[AC-15]` `[AC-18]` `[Phase 2]` `[Size: S]` 编写预警解释字段与建议依据链校验的测试（对象/方向/幅度/依据、≥4 项、依据为空）。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/domain/proposal/TraceabilityTest.java`
  - **依赖**：T002
  - **验证**：断言预警四要素齐全、建议不足 4 项或依据为空时拒绝发布
  - **完成判据**：覆盖 AC-15 可解释与 AC-18 可追溯
  - **来源**：`spec.md#REQ-08, REQ-11, AC-15, AC-18`

- [x] **T019** `[AC-15]` `[AC-18]` `[Phase 2]` `[Size: M]` 实现 `AlertFactory` 与 `ProposalTraceabilityChecker` 通过 T018。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/domain/forecast/AlertFactory.java`、`backend/data-service/src/main/java/cn/njuit/data/domain/proposal/ProposalTraceabilityChecker.java`
  - **依赖**：T018
  - **验证**：T018 全绿
  - **完成判据**：依据链要求至少关联 1 条统计或预测结果，且引用可解析
  - **来源**：`spec.md#AC-15, AC-18`、`db-design.md#TABLE-28`

- [x] **T020** `[AC-12]` `[Phase 2]` `[Size: S]` 编写值对象与区域目录测试（区域编码合法性、年度格式、置信度边界 0/1）。
  - **文件**：`backend/common/src/test/java/cn/njuit/common/domain/common/ValueObjectTest.java`
  - **依赖**：T002
  - **验证**：非法区域码、非法年度、置信度 -0.1 / 1.1 均被拒绝
  - **完成判据**：值对象不可变且构造即校验
  - **来源**：`spec.md#AC-12`、`plan.md#2 关键抽象`

- [x] **T021** `[AC-12]` `[Phase 2]` `[Size: S]` 实现 `RegionCode`、`AcademicYear`、`Confidence` 与 `RegionCatalog` 通过 T020。
  - **文件**：`backend/common/src/main/java/cn/njuit/common/domain/RegionCode.java`、`backend/common/src/main/java/cn/njuit/common/domain/AcademicYear.java`、`backend/common/src/main/java/cn/njuit/common/domain/Confidence.java`、`backend/common/src/main/java/cn/njuit/common/domain/RegionCatalog.java`
  - **依赖**：T020
  - **验证**：T020 全绿
  - **完成判据**：区域目录覆盖江苏/浙江/上海/安徽省级与地市级编码
  - **来源**：`plan.md#2 关键抽象`、`spec.md#AC-12`

## 4. Phase 3 — 应用层与后端主链路

- [x] **T022** `[AC-01]` `[Phase 3]` `[Size: M]` 编写导入提交/校验/确认入库的集成测试（含未授权整批拒绝、非法记录整批回滚、半批不入库）。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/ingest/ImportConfirmTest.java`
  - **依赖**：T011, T013, T003
  - **验证**：`mvn -q -Dtest=ImportConfirmTest test` 全绿；断言批次、追溯字段、无半成品数据
  - **完成判据**：AC-01 三条追溯字段（来源/批次/时间/操作人）均有断言
  - **来源**：`spec.md#REQ-01, AC-01`、`db-design.md#TABLE-02`

- [x] **T023** `[AC-01]` `[Phase 3]` `[Size: M]` 实现来源与导入的 Controller、应用服务与 Mapper 通过 T022。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/SourceController.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ImportController.java`、`backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`、`backend/data-service/src/main/java/cn/njuit/data/persistence/DataSourceMapper.java`、`backend/data-service/src/main/resources/mapper/DataSourceMapper.xml`、`backend/data-service/src/main/java/cn/njuit/data/persistence/ImportBatchMapper.java`、`backend/data-service/src/main/resources/mapper/ImportBatchMapper.xml`
  - **依赖**：T022
  - **验证**：T022 全绿；`/api/v1/imports` 契约与 `docs/api-contract.md#2` 一致
  - **完成判据**：事务边界在应用服务层；Mapper 无自提交
  - **来源**：`spec.md#AC-01`、`plan.md#2 依赖规则`、`docs/api-contract.md#2`

- [x] **T024** `[AC-05]` `[AC-06]` `[Phase 3]` `[Size: M]` 编写单条溯源查询与覆盖新版本的集成测试。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/masterdata/TraceAndVersionTest.java`
  - **依赖**：T023
  - **验证**：断言详情返回来源/批次/时间/操作人；覆盖后旧版本可查、当前版本唯一
  - **完成判据**：`record_version` 只追加（更新被拒）亦有断言
  - **来源**：`spec.md#REQ-03, AC-05, AC-06`、`db-design.md#TABLE-09`

- [x] **T025** `[AC-05]` `[AC-06]` `[Phase 3]` `[Size: M]` 实现溯源查询、版本链与覆盖写入通过 T024。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/masterdata/RecordQueryService.java`、`backend/data-service/src/main/java/cn/njuit/data/application/masterdata/RecordVersionService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/RecordController.java`、`backend/data-service/src/main/java/cn/njuit/data/persistence/RecordVersionMapper.java`、`backend/data-service/src/main/resources/mapper/RecordVersionMapper.xml`
  - **依赖**：T024
  - **验证**：T024 全绿
  - **完成判据**：覆盖走单事务；版本号由服务端生成，不接受客户端传入
  - **来源**：`spec.md#AC-05, AC-06`、`db-design.md#CONSTRAINT-19/29`

- [x] **T026** `[AC-10]` `[AC-11]` `[Phase 3]` `[Size: M]` 编写技能修正、同义合并与引用迁移的集成测试。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/masterdata/SkillMaintenanceTest.java`
  - **依赖**：T025
  - **验证**：断言修正留痕（历史值/修正人）、合并后引用统一、循环合并被拒
  - **完成判据**：AC-10 的重算触发与 AC-11 的映射同步均有断言
  - **来源**：`spec.md#REQ-05, AC-10, AC-11`、`db-design.md#INDEX-10/12`

- [x] **T027** `[AC-10]` `[AC-11]` `[Phase 3]` `[Size: M]` 实现技能修正、合并与别名维护通过 T026。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/masterdata/SkillMaintenanceService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/SkillController.java`、`backend/data-service/src/main/java/cn/njuit/data/persistence/SkillMapper.java`、`backend/data-service/src/main/resources/mapper/SkillMapper.xml`
  - **依赖**：T026
  - **验证**：T026 全绿
  - **完成判据**：合并为单事务，引用迁移与版本记录同提交
  - **来源**：`spec.md#AC-10, AC-11`、`plan.md#4 事务表`

- [x] **T028** `[AC-08]` `[Phase 3]` `[Size: M]` 编写抽取任务领取、复核门禁与待复核不计统计的集成测试。
  - **文件**：`backend/ai-service/src/test/java/cn/njuit/ai/extract/ExtractReviewTest.java`
  - **依赖**：T015, T023
  - **验证**：断言抽取任务原子领取、复核后 `stat_eligible` 翻转、待复核不进入热度查询
  - **完成判据**：AC-08 的「不进入正式技能统计」有端到端断言
  - **来源**：`spec.md#REQ-04, AC-08`、`db-design.md#INDEX-15/20`

- [x] **T029** `[AC-08]` `[Phase 3]` `[Size: M]` 实现抽取任务、复核队列与结果写入通过 T028。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractTaskService.java`、`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ReviewService.java`、`backend/ai-service/src/main/java/cn/njuit/ai/interfaces/web/ExtractController.java`（原卡写 data-service 路径；任务表在 ai_db，改由 ai-service 暴露接口，避免跨服务直连数据库）、`backend/ai-service/src/main/java/cn/njuit/ai/interfaces/web/AiExceptionHandler.java`；实现用 JdbcTemplate，未建 ExtractTaskMapper
  - **依赖**：T028
  - **验证**：T028 全绿
  - **完成判据**：任务领取用条件更新（CAS），并发仅一个 Worker 成功
  - **来源**：`spec.md#AC-08`、`plan.md#1 D4`

- [x] **T030** `[ARCH-D5]` `[Phase 3]` `[Size: M]` 实现 `AiGateway` HTTP 适配器与单实例 Worker（超时、重试、失败转人工队列）。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/domain/ai/AiGateway.java`、`backend/ai-service/src/main/java/cn/njuit/ai/ai/HttpAiGatewayAdapter.java`、`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractWorker.java`
  - **依赖**：T029
  - **验证**：用本地 stub 服务模拟超时与 500；断言任务置 `QUEUED`、`job_skill` 无写入、日志含 traceId
  - **完成判据**：网关不可用时绝不产生低质量数据（RSK-03）
  - **来源**：`plan.md#1 D5`、`spec.md#SCN-02 异常场景`

- [x] **T031** `[AC-12]` `[Phase 3]` `[Size: M]` 编写热度/趋势快照生成与数值回溯的集成测试。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/analysis/StatSnapshotTest.java`
  - **依赖**：T021, T029
  - **验证**：断言同口径重复请求命中既有快照、任一数值可回溯到批次集合
  - **完成判据**：AC-12 的可回溯性通过批次列表断言
  - **来源**：`spec.md#REQ-06, AC-12`、`db-design.md#TABLE-13/14`

- [x] **T032** `[AC-12]` `[Phase 3]` `[Size: M]` 实现统计快照、趋势与关联查询通过 T031。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/analysis/StatService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/StatController.java`、`backend/data-service/src/main/java/cn/njuit/data/persistence/StatMapper.java`、`backend/data-service/src/main/resources/mapper/StatMapper.xml`
  - **依赖**：T031
  - **验证**：T031 全绿
  - **完成判据**：统计 SQL 只读 `stat_eligible=1` 的 `job_skill`
  - **来源**：`spec.md#AC-12`、`db-design.md#INDEX-14`

- [x] **T033** `[AC-13]` `[AC-16]` `[AC-15]` `[Phase 3]` `[Size: M]` 编写预测快照、发布、复算与预警生成的集成测试。
  - **文件**：`backend/ai-service/src/test/java/cn/njuit/ai/forecast/ForecastPublishTest.java`
  - **依赖**：T017, T019, T023
  - **验证**：断言发布绑定模型版本与输入快照、复算差异在区间内、预警含四要素
  - **完成判据**：AC-13/16/15 均有断言；样本不足路径拒绝发布
  - **来源**：`spec.md#AC-13, AC-15, AC-16`、`db-design.md#TABLE-16/18`

- [x] **T034** `[AC-13]` `[AC-16]` `[AC-15]` `[Phase 3]` `[Size: M]` 实现预测服务（快照/计算/发布/复算/预警）通过 T033。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/application/forecast/ForecastService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ForecastController.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/AlertController.java`、`backend/ai-service/src/main/java/cn/njuit/ai/persistence/ForecastMapper.java`、`backend/ai-service/src/main/resources/mapper/ForecastMapper.xml`
  - **依赖**：T033
  - **验证**：T033 全绿
  - **完成判据**：预测输入序列落 `forecast_input_series`（物理副本），复算只读快照
  - **来源**：`spec.md#AC-13/15/16`、`db-design.md#TABLE-17`

- [x] **T035** `[AC-17]` `[Phase 3]` `[Size: M]` 编写课程覆盖与缺口查询的集成测试。
  - **文件**：`backend/curriculum-service/src/test/java/cn/njuit/curriculum/curriculum/CoverageTest.java`
  - **依赖**：T025
  - **验证**：断言返回覆盖知识点、对应岗位技能、未覆盖缺口三类数据
  - **完成判据**：AC-17 的「显式标注缺口」有断言
  - **来源**：`spec.md#REQ-10, AC-17`、`db-design.md#TABLE-23/24`

- [x] **T036** `[AC-17]` `[Phase 3]` `[Size: M]` 实现课程、知识点与映射维护通过 T035。
  - **文件**：`backend/curriculum-service/src/main/java/cn/njuit/curriculum/application/curriculum/CourseService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/CourseController.java`、`backend/curriculum-service/src/main/java/cn/njuit/curriculum/persistence/CourseMapper.java`、`backend/curriculum-service/src/main/resources/mapper/CourseMapper.xml`
  - **依赖**：T035
  - **验证**：T035 全绿
  - **完成判据**：映射变更写 `record_version`，课程下线只标记失效
  - **来源**：`spec.md#AC-17`、`db-design.md#INDEX-30/31`

- [x] **T037** `[AC-19]` `[Phase 3]` `[Size: M]` 编写案例上传、关联知识点、检索与版本查询的集成测试。
  - **文件**：`backend/curriculum-service/src/test/java/cn/njuit/curriculum/curriculum/CaseResourceTest.java`
  - **依赖**：T036
  - **验证**：断言按技能点/课程可检索、版本可查、重复上传处理
  - **完成判据**：AC-19 的检索与关联断言齐全
  - **来源**：`spec.md#REQ-12, AC-19`、`db-design.md#TABLE-25/26`

- [x] **T038** `[AC-19]` `[Phase 3]` `[Size: M]` 实现案例资源上传、检索与版本通过 T037。
  - **文件**：`backend/curriculum-service/src/main/java/cn/njuit/curriculum/application/curriculum/CaseResourceService.java`、`backend/curriculum-service/src/main/java/cn/njuit/curriculum/interfaces/web/CaseController.java`、`backend/curriculum-service/src/main/java/cn/njuit/curriculum/storage/LocalFileStore.java`（实施偏差：案例资源归属课程域，落 curriculum-service 而非 data-service）
  - **依赖**：T037
  - **验证**：T037 全绿；上传超限返回 413
  - **完成判据**：文件只存本地卷，路径防穿越；下载校验权限
  - **来源**：`spec.md#AC-19`、`plan.md#2 FileStore`

- [x] **T039** `[AC-18]` `[Phase 3]` `[Size: M]` 编写年度建议生成、评审与依据链还原的集成测试。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/proposal/ProposalFlowTest.java`
  - **依赖**：T019, T034, T036
  - **验证**：断言 ≥4 项、每项依据可还原、评审状态机流转与并发评审 409
  - **完成判据**：AC-18 的「每项可追溯到数据与预测」有断言
  - **来源**：`spec.md#REQ-11, AC-18`、`db-design.md#TABLE-27..29`

- [x] **T040** `[AC-18]` `[Phase 3]` `[Size: M]` 实现建议、依据、评审与项目清单服务通过 T039。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/proposal/ProposalService.java`、`backend/data-service/src/main/java/cn/njuit/data/interfaces/web/ProposalController.java`、`backend/data-service/src/main/java/cn/njuit/data/persistence/ProposalMapper.java`、`backend/data-service/src/main/resources/mapper/ProposalMapper.xml`
  - **依赖**：T039
  - **验证**：T039 全绿
  - **完成判据**：评审用条件更新；建议状态机不可跳步
  - **来源**：`spec.md#AC-18`、`plan.md#4 事务表`

- [x] **T041** `[AC-21]` `[Phase 3]` `[Size: M]` 编写认证、权限与越权拒绝的集成测试（五类角色矩阵）。
  - **文件**：`backend/system-service/src/test/java/cn/njuit/system/system/AuthPermissionTest.java`
  - **依赖**：T002, T007
  - **验证**：断言教师调用导入接口 403 且审计留痕、审计员只读、权限缓存 5 分钟生效
  - **完成判据**：AC-21 的「拒绝并记录」双断言
  - **来源**：`spec.md#REQ-14, AC-21`、`plan.md#1 D3`

- [x] **T042** `[AC-21]` `[Phase 3]` `[Size: M]` 实现 JWT 认证、方法级权限与权限缓存通过 T041。
  - **文件**：`backend/system-service/src/main/java/cn/njuit/system/application/system/AuthService.java`、`backend/gateway-service/src/main/java/cn/njuit/gateway/filter/JwtFilter.java`、`backend/system-service/src/main/java/cn/njuit/system/security/PermissionCache.java`、`backend/system-service/src/main/java/cn/njuit/system/application/system/CurrentUser.java`
  - **依赖**：T041
  - **验证**：T041 全绿
  - **完成判据**：权限来源 `sys_role_permission`；三员分立规则在鉴权层显式表达
  - **来源**：`spec.md#AC-21`、`db-design.md#TABLE-33/35`

- [x] **T043** `[AC-20]` `[AC-22]` `[Phase 3]` `[Size: M]` 编写审计写入、只读不可改与报表导出的集成测试。
  - **文件**：`backend/system-service/src/test/java/cn/njuit/system/audit/AuditAndExportTest.java`
  - **依赖**：T042, T007
  - **验证**：断言改删日志被拒且尝试被记录（`CONSTRAINT-28`）、导出内容与日志一致、导出本身入审计
  - **完成判据**：AC-20/AC-22 双覆盖，含审计失败阻断主操作的 503 断言
  - **来源**：`spec.md#REQ-13, REQ-15, AC-20, AC-22`

- [x] **T044** `[AC-20]` `[AC-22]` `[Phase 3]` `[Size: M]` 实现审计切面、审计查询与报表导出通过 T043。
  - **文件**：`backend/system-service/src/main/java/cn/njuit/system/application/audit/AuditAspect.java`、`backend/system-service/src/main/java/cn/njuit/system/application/audit/AuditService.java`、`backend/system-service/src/main/java/cn/njuit/system/interfaces/web/AuditController.java`、`backend/system-service/src/main/java/cn/njuit/system/persistence/AuditMapper.java`、`backend/system-service/src/main/resources/mapper/AuditMapper.xml`
  - **依赖**：T043
  - **验证**：T043 全绿
  - **完成判据**：审计写 `REQUIRES_NEW` 独立事务，失败抛 `AUDIT_UNAVAILABLE` 并回滚主操作
  - **来源**：`spec.md#AC-20/22`、`plan.md#4 事务表`

## 5. Phase 4 — 前端 API 接入层

- [x] **T045** `[ARCH-D1]` `[Phase 4]` `[Size: M]` 实现前端 API 类型、客户端封装与错误映射骨架（对齐 `docs/api/contract.json`）。
  - **文件**：`frontend/src/types/api.ts`、`frontend/src/api/client.ts`、`frontend/src/api/errorMap.ts`、`frontend/src/utils/env.ts`
  - **依赖**：T009, T023
  - **验证**：`pnpm typecheck` 通过；与服务端 DTO 字段逐一比对无差异
  - **完成判据**：错误码映射覆盖 `docs/api-contract.md#3` 全部业务码
  - **来源**：`plan.md#3 联动约束`、`docs/api-contract.md#4`

- [x] **T046** `[AC-01]` `[AC-02]` `[Phase 4]` `[Size: S]` 编写导入与来源 Store 的交互测试（Mock 成功/422/403 三态）。
  - **文件**：`frontend/src/stores/import.test.ts`
  - **依赖**：T045
  - **验证**：`pnpm test` 通过；断言四态与错误文案
  - **完成判据**：AC-01/AC-02 的前端错误路径有断言
  - **来源**：`spec.md#AC-01, AC-02`、`plan.md#3 状态策略`

- [x] **T047** `[AC-01]` `[AC-02]` `[Phase 4]` `[Size: S]` 实现导入与来源 Store 通过 T046。
  - **文件**：`frontend/src/stores/import.ts`、`frontend/src/stores/source.ts`、`frontend/src/mocks/import.mock.ts`
  - **依赖**：T046
  - **验证**：T046 全绿
  - **完成判据**：Store 不向组件抛未处理异常；Mock 与契约类型一致
  - **来源**：`spec.md#AC-01/02`、`plan.md#3`

- [x] **T048** `[AC-05]` `[AC-08]` `[AC-13]` `[Phase 4]` `[Size: M]` 编写主数据、复核、预测三类 Store 的测试并实现。
  - **文件**：`frontend/src/stores/masterdata.test.ts`、`frontend/src/stores/review.test.ts`、`frontend/src/stores/forecast.test.ts`、`frontend/src/stores/masterdata.ts`、`frontend/src/stores/review.ts`、`frontend/src/stores/forecast.ts`、`frontend/src/mocks/masterdata.mock.ts`
  - **依赖**：T047
  - **验证**：`pnpm test` 通过；断言版本链、复核状态、预测区间展示字段
  - **完成判据**：AC-05/08/13 展示字段在前端类型中可空性正确
  - **来源**：`spec.md#AC-05/08/13`、`plan.md#3`

## 6. Phase 5 — 前端页面与交互

- [x] **T049** `[AC-21]` `[Phase 5]` `[Size: M]` 实现登录页、应用布局与路由守卫（按角色隐藏入口，越权跳 403 页）。
  - **文件**：`frontend/src/views/LoginView.vue`、`frontend/src/layouts/MainLayout.vue`、`frontend/src/router/guards.ts`、`frontend/src/views/ForbiddenView.vue`
  - **依赖**：T042, T045
  - **验证**：教师登录后看不到「导入确认」「建议审批」入口；直接输入 URL 被拦截并提示
  - **完成判据**：AC-21 在 UI 层的两条路径（隐藏 + 拦截）均可见
  - **来源**：`spec.md#AC-21`、`plan.md#3 状态策略`

- [x] **T050** `[AC-01]` `[AC-02]` `[Phase 5]` `[Size: M]` 实现来源登记与导入页（上传、校验结果、错误明细、确认入库）。
  - **文件**：`frontend/src/views/SourceListView.vue`、`frontend/src/views/ImportListView.vue`、`frontend/src/views/ImportDetailView.vue`、`frontend/src/components/ImportErrorTable.vue`
  - **依赖**：T049, T047
  - **验证**：上传样例文件后展示逐行错误；未授权来源提交展示 422 文案
  - **完成判据**：四态（加载/空/错误/无权限）齐全；确认入库按钮受状态控制
  - **来源**：`spec.md#AC-01/02`、`docs/api-contract.md#1`

- [x] **T051** `[AC-05]` `[AC-06]` `[Phase 5]` `[Size: M]` 实现主数据页面（企业/岗位/招聘需求、版本链、溯源信息）。
  - **文件**：`frontend/src/views/MasterDataView.vue`、`frontend/src/views/JobDetailView.vue`、`frontend/src/components/VersionTimeline.vue`、`frontend/src/components/SourceBadge.vue`
  - **依赖**：T049, T048
  - **验证**：任意记录详情显示来源、批次、时间、操作人；版本链可展开对比
  - **完成判据**：AC-05/06 的可见字段与后端 DTO 一致
  - **来源**：`spec.md#AC-05/06`、`docs/api-contract.md#4`

- [x] **T052** `[AC-07]` `[AC-08]` `[AC-10]` `[AC-11]` `[Phase 5]` `[Size: M]` 实现技能复核页（分级标记、复核决定、修正、同义合并）。
  - **文件**：`frontend/src/views/SkillReviewView.vue`、`frontend/src/components/RiskBadge.vue`、`frontend/src/components/SkillMergeDialog.vue`
  - **依赖**：T049, T048
  - **验证**：关键字段显示「待复核」且不显示生效标记；合并后列表即时更新
  - **完成判据**：AC-07/08/10/11 的操作路径均可达
  - **来源**：`spec.md#AC-07/08/10/11`

- [x] **T053** `[AC-12]` `[Phase 5]` `[Size: M]` 实现分析页（热度热力图、趋势线、关联网络、口径说明）。
  - **文件**：`frontend/src/views/AnalysisView.vue`、`frontend/src/components/HeatMap.vue`、`frontend/src/components/TrendChart.vue`、`frontend/src/components/AssociationGraph.vue`
  - **依赖**：T049, T048
  - **验证**：切换区域/窗口后图表刷新；口径说明随图展示
  - **完成判据**：AC-12 的可回溯入口（查看批次）存在
  - **来源**：`spec.md#AC-12`

- [x] **T054** `[AC-13]` `[AC-15]` `[Phase 5]` `[Size: M]` 实现预测页（发起、发布、复算、排行、预警清单与关闭）。
  - **文件**：`frontend/src/views/ForecastView.vue`、`frontend/src/views/AlertListView.vue`、`frontend/src/components/ForecastTable.vue`
  - **依赖**：T049, T048
  - **验证**：预测行展示数值+区间+方法说明；样本不足时展示「仅供参考」标签
  - **完成判据**：AC-13/15 的展示要素齐全，发布前需二次确认
  - **来源**：`spec.md#AC-13/15`

- [x] **T055** `[AC-17]` `[AC-19]` `[Phase 5]` `[Size: M]` 实现课程覆盖与案例资源页（覆盖/缺口、检索、上传、版本）。
  - **文件**：`frontend/src/views/CourseCoverageView.vue`、`frontend/src/views/CaseResourceView.vue`
  - **依赖**：T049, T048
  - **验证**：课程详情显示覆盖知识点与缺口；案例按知识点检索命中
  - **完成判据**：AC-17/19 的缺口标注与检索结果可点击进入详情
  - **来源**：`spec.md#AC-17/19`
  - **实现补记**：课程列表与覆盖接口由 curriculum-service 的 `CourseController`（GET /api/v1/courses、GET /api/v1/courses/{id}/coverage）在联调时补齐；案例上传走既有 `POST /api/v1/cases`。

- [x] **T056** `[AC-18]` `[Phase 5]` `[Size: M]` 实现年度建议与配套项目清单页（依据链、评审、归档）。
  - **文件**：`frontend/src/views/ProposalListView.vue`、`frontend/src/views/ProposalDetailView.vue`、`frontend/src/components/EvidencePanel.vue`
  - **依赖**：T049, T047
  - **验证**：建议详情可逐条展开依据；评审操作后状态即时刷新
  - **完成判据**：AC-18 的「依据可追溯」在 UI 上可验证
  - **来源**：`spec.md#AC-18`

- [x] **T057** `[AC-20]` `[AC-21]` `[AC-22]` `[Phase 5]` `[Size: M]` 实现审计与系统管理页（日志筛选、只读提示、导出、用户角色）。
  - **文件**：`frontend/src/views/AuditView.vue`（复用既有路由页，未另建 AuditLogView）、`frontend/src/views/UserRoleView.vue`、`frontend/src/components/AuditExportDialog.vue`、`frontend/src/stores/audit.ts`、`frontend/src/stores/userAdmin.ts`；后端 `system-service/.../interfaces/web/UserController.java`、`application/user/UserAdminService.java`
  - **依赖**：T049, T047
  - **验证**：审计员界面无编辑/删除入口；导出后提示生成时间与操作人
  - **完成判据**：AC-20/22 的 UI 约束可见，AC-21 的角色管理可操作
  - **来源**：`spec.md#AC-20/21/22`

## 7. Phase 6 — 联调、鉴权与契约补强

- [x] **T058** `[AC-02]` `[AC-14]` `[Phase 6]` `[Size: S]` 完成 4xx/5xx 错误文案映射与 422 业务码提示（含「为什么 + 怎么办」）。
  - **文件**：`frontend/src/api/errorMap.ts`、`frontend/src/components/ErrorState.vue`
  - **依赖**：T057
  - **验证**：逐码触发（422 四类、403、503）并检查文案与处理入口
  - **完成判据**：无裸英文错误码直接暴露给用户
  - **来源**：`docs/api-contract.md#3`、`plan.md#3 联动约束`

- [x] **T059** `[ARCH-D2]` `[Phase 6]` `[Size: S]` 建立契约同步检查：后端导出 `contract.json`，前端脚本比对字段与可空性，CI 阻断差异。
  - **文件**：`docs/api/contract.json`、`frontend/scripts/check-contract.mjs`、`.github/workflows/contract.yml`
  - **依赖**：T045, T044
  - **验证**：故意删除一个字段后脚本退出码非 0
  - **完成判据**：契约差异在 CI 可见，阻断合并
  - **来源**：`plan.md#3 联动约束`

- [x] **T060** `[AC-20]` `[Phase 6]` `[Size: S]` 联调审计失败阻断：模拟审计库不可写，主操作返回 503 且不落业务数据。
  - **文件**：`backend/system-service/src/test/java/cn/njuit/system/audit/AuditFailClosedTest.java`、`docs/ops/audit-fail-closed.md`
  - **依赖**：T044, T057
  - **验证**：故障注入下业务表 0 新增、响应 503、告警日志含 traceId
  - **完成判据**：AC-20 的失败路径与正常路径均验证
  - **来源**：`plan.md#4 事务表`、`spec.md#AC-20`

- [x] **T061** `[AC-21]` `[Phase 6]` `[Size: S]` 完成五类角色 × 关键动作的权限联调矩阵（含前端拦截与后端拒绝双验证）。
  - **文件**：`docs/ops/permission-matrix.md`、`frontend/src/router/guards.test.ts`
  - **依赖**：T042, T049
  - **验证**：矩阵逐格执行，前端拦截或后端 403 至少命中一种
  - **完成判据**：35 格矩阵无空项
  - **来源**：`spec.md#REQ-14, AC-21`

- [x] **T062** `[ARCH-D3]` `[Phase 6]` `[Size: S]` 贯通 TraceId 与结构化日志（请求头透传、MDC、审计 request_id）。
  - **文件**：`backend/common/src/main/java/cn/njuit/common/web/TraceIdFilter.java`、`backend/gateway/src/main/resources/logback-spring.xml`
  - **依赖**：T044
  - **验证**：一次导入请求的响应头、应用日志、`audit_log.request_id` 三处 traceId 相同
  - **完成判据**：三处可关联检索
  - **来源**：`plan.md#4 可观测性`

## 8. Phase 7 — E2E、可观测性与收尾

- [x] **T063** `[AC-01]` `[AC-04]` `[AC-06]` `[AC-12]` `[AC-16]` `[Phase 7]` `[Size: M]` 编写主链路 E2E：导入→确认→复核→统计→预测→复算。
  - **文件**：`frontend/e2e/main-flow.spec.ts`、`frontend/e2e/fixtures/sample-import.csv`
  - **依赖**：T054, T053, T052
  - **验证**：`pnpm e2e` 全绿；固定样例数据可重复执行
  - **完成判据**：链路中每一步的追溯与状态在 UI 可见
  - **来源**：`plan.md#5 测试分层`、`spec.md#AC-01/04/06/12/16`

- [x] **T064** `[AC-18]` `[AC-20]` `[AC-22]` `[Phase 7]` `[Size: S]` 编写建议与审计 E2E：年度建议≥4 项→评审→审计导出→日志不可改。
  - **文件**：`frontend/e2e/proposal-audit.spec.ts`
  - **依赖**：T056, T057
  - **验证**：E2E 断言建议数量、依据链可展开、导出文件含生成时间与操作人
  - **完成判据**：AC-18/20/22 的端到端断言齐全
  - **来源**：`spec.md#AC-18/20/22`

- [x] **T065** `[ARCH-D4]` `[Phase 7]` `[Size: S]` 实现健康检查与每日巡检（版本孤儿、批次卡中间态、预测长期构建中）。
  - **文件**：`backend/system-service/src/main/java/cn/njuit/system/application/system/InspectionJob.java`、`backend/common/src/main/java/cn/njuit/common/web/HealthController.java`
  - **依赖**：T044
  - **验证**：人为制造孤儿版本与卡住批次，巡检日志各命中一条
  - **完成判据**：巡检结果可查且有告警级别区分
  - **来源**：`plan.md#4 可观测性`

- [x] **T066** `[Phase 7]` `[Size: S]` 发布前检查：26 条 AC 测试记录、契约同步、迁移可重放、文档与状态回填。
  - **文件**：`docs/release-checklist.md`、`AGENTS.md`
  - **依赖**：T058–T065
  - **验证**：逐项勾选并附命令输出；`mvn verify` 与 `pnpm build && pnpm test` 全绿
  - **完成判据**：checklist 无未勾选项；AGENTS §8 状态更新为「代码已初始化」
  - **来源**：`plan.md#6 实施路径`、`AGENTS.md#6 工程约定`

## 8.5 Phase 2–3 补强任务（AC-23..26，按标签在对应 Phase 执行）

- [x] **T067** `[AC-23]` `[Phase 2]` `[Size: S]` 编写导入幂等策略测试：同源同文件二次提交返回既有批次、指纹不同则新建、跨源同文件不互斥。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicyTest.java`
  - **依赖**：T005
  - **验证**：3 条用例断言返回既有 `batch_id` / 新建 / 不冲突
  - **完成判据**：覆盖 INV-08 与 AC-23 的正反例
  - **来源**：`spec.md#INV-08, AC-23`、`db-design.md#CONSTRAINT-30`

- [x] **T068** `[AC-23]` `[Phase 2]` `[Size: S]` 实现 `ImportIdempotencyPolicy`（sha256 指纹 + 来源维度唯一键）并通过 T067。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/domain/ingest/ImportIdempotencyPolicy.java`、`backend/data-service/src/main/java/cn/njuit/data/application/ingest/IngestApplicationService.java`
  - **依赖**：T067
  - **验证**：T067 全绿；重复提交接口返回 200 既有批次而非 409
  - **完成判据**：唯一键冲突被转换为幂等返回，不产生第二批次
  - **来源**：`spec.md#AC-23`、`plan.md#4 事务表`

- [x] **T069** `[AC-24]` `[Phase 3]` `[Size: S]` 编写隔离数据不参与统计/预测的测试（隔离、待补全、正常三态对比）。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/analysis/QuarantineExclusionTest.java`
  - **依赖**：T005, T030
  - **验证**：同一技能在含隔离数据与排除后计数不同；预测输入快照不含隔离行
  - **完成判据**：覆盖 AC-24 与 INV-09，口径说明含隔离数量
  - **来源**：`spec.md#INV-09, AC-24`

- [x] **T070** `[AC-24]` `[Phase 3]` `[Size: S]` 实现统计与预测输入的隔离过滤并通过 T069。
  - **文件**：`backend/data-service/src/main/resources/db/migration/V6__eligible_job_skill_view.sql`、`backend/data-service/src/main/java/cn/njuit/data/application/analysis/StatService.java`、`StatMapper.xml`
  - **依赖**：T069
  - **验证**：T069 全绿；`stat_result` 与 `forecast_input_series` 落库前统一走同一过滤器
  - **完成判据**：过滤逻辑单点实现，两个调用方复用
  - **来源**：`spec.md#AC-24`、`plan.md#4 事务表`

- [x] **T071** `[AC-25]` `[Phase 3]` `[Size: S]` 编写覆盖导入复核测试：PENDING 不可生效、APPROVED 生效、REJECTED 终止、发起人自审被拒。
  - **文件**：`backend/system-service/src/test/java/cn/njuit/system/domain/review/ReviewRequestPolicyTest.java`
  - **依赖**：T008
  - **验证**：4 条用例；自审返回 403；未复核批次 `status` 保持原值
  - **完成判据**：覆盖 INV-10 与 AC-25 的四种状态路径
  - **来源**：`spec.md#INV-10, AC-25`、`db-design.md#CONSTRAINT-33`

- [x] **T072** `[AC-25]` `[Phase 3]` `[Size: M]` 实现复核单服务与覆盖导入绑定：发起、审批、生效、拒绝，并接入 `data-service` 覆盖流程。
  - **文件**：`backend/system-service/src/main/java/cn/njuit/system/application/review/ReviewService.java`、`ReviewRequestPolicy.java`、`HttpReviewApplier.java`、`backend/data-service/src/main/java/cn/njuit/data/application/ingest/OverwriteReviewService.java`、`backend/data-service/src/main/resources/db/migration/V5__overwrite_staging.sql`
  - **依赖**：T071
  - **验证**：T071 全绿；覆盖批次 `APPLIED` 前必须存在 `APPROVED` 复核单
  - **完成判据**：复核单状态机与 `plan.md` 一致，接口在 `docs/api-contract.md` 的 `/reviews` 下可见
  - **来源**：`spec.md#AC-25`、`plan.md#4`

- [x] **T073** `[AC-26]` `[Phase 3]` `[Size: S]` 编写提示词版本与重放测试：同 `prompt_version + model_version + input_hash` 返回同结果，版本变更后旧结果仍可重放。
  - **文件**：`backend/ai-service/src/test/java/cn/njuit/ai/application/extract/PromptReplayTest.java`
  - **依赖**：T006
  - **验证**：固定输入重放两次结果一致；`prompt_version` 缺失时拒绝调用
  - **完成判据**：覆盖 AC-26 与 INV-04 的模型/版本记录要求
  - **来源**：`spec.md#AC-26`、`docs/prompts/ai-business-prompts.md#版本记录`

- [x] **T074** `[AC-26]` `[Phase 3]` `[Size: S]` 实现 `PromptRegistry` 与调用记录（版本、模型、输入指纹、耗时、结果摘要）并通过 T073。
  - **文件**：`backend/ai-service/src/main/java/cn/njuit/ai/infrastructure/prompt/PromptRegistry.java`、`backend/ai-service/src/main/java/cn/njuit/ai/application/extract/ExtractTaskService.java`
  - **依赖**：T073
  - **验证**：T073 全绿；`extract_result` 保存 `prompt_version`、`model_version`、`input_hash`
  - **完成判据**：提示词正文不进入代码，只存版本引用
  - **来源**：`spec.md#AC-26`、`docs/prompts/ai-business-prompts.md`

- [x] **T075** `[AC-27]` `[Phase 3]` `[Size: S]` `[非TDD]` 建立 `region_dict` 区域字典：覆盖数据集中 270 个城市到省/直辖市的映射，未命中城市进隔离并登记质量台账。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/dataset/DatasetImportService.java`（`ensureRegions()`）、`backend/data-service/src/main/resources/dataset/city-province.json`
  - **依赖**：T005
  - **验证**：`SELECT COUNT(*) FROM region_dict` = 270；导入 13,464 行后 `region_province` 为空/未知的行数为 0；`uk_region_city` 由 `INSERT IGNORE` 保证幂等
  - **完成判据**：城市→省映射无歧义；字典只增不改（INV-06）
  - **说明**：卡片原写 `V2_1__region_dict.sql` + `seed/region_dict.csv`，实际城市映射来自用户数据集（城市名唯一，不重复），以 JSON 资源随代码发布，迁移已在 V2 建表。
  - **来源**：`db-design.md#TABLE-38`、`spec.md#AC-27`

- [x] **T076** `[AC-01]` `[Phase 3]` `[Size: M]` `[非TDD]` 将智联招聘 2024 数据集（13,464 行 × 19 列）登记来源、建立导入批次并全量入库，形成首期数据基线。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/dataset/{DatasetImportService,ZhilianWorkbookReader,DatasetTaxonomy}.java`、`interfaces/web/DatasetController.java`、`scripts/sample-import` 同链路
  - **依赖**：T005、T075
  - **验证**（实跑 batch 12，2026-12-03）：`import_batch` total_rows=13,464、status=IMPORTED、来源 ZL2024；`job_posting`=13,380（84 个重复键按覆盖处理，`record_version`=84）；`enterprise`=1,931；`job`=11,855；`region_province` 未知=0；描述 HTML 标签残留=0；407 条无薪资（数据集原空）。
  - **完成判据**：溯源可查（INV-01）；重复导入命中 AC-23 幂等；按省/市与发布年份可出数
  - **说明**：卡片原写「13,464 行全部落 job_posting、岗位 8,769 种」——按 INV-08 同键覆盖后是 13,380 条招聘需求；8,769 是数据集里全局不同的岗位名称数，`job` 表按企业聚合后为 11,855 行。
  - **来源**：`spec.md#REQ-01, AC-01, AC-27`、智联招聘 2024 数据集、用户 2026-11-30 指令

- [x] **T077** `[AC-27]` `[Phase 3]` `[Size: M]` 编写数据集导入验收测试：全量落库、`dedupe_key` 唯一、HTML 标签残留 0、城市映射 100%、重复导入新增 0 行。
  - **文件**：`backend/data-service/src/test/java/cn/njuit/data/dataset/DatasetImportTest.java`（2 例：3 行 mini xlsx 清洗/覆盖/枚举断言 + 重复上传返回既有批次）、`DatasetTaxonomyTest.java`（6 例）
  - **依赖**：T075、T076
  - **验证**：`mvn -q -pl data-service -am test -Dtest=DatasetImportTest` 通过（2/2，59.8s）；全量验收记录见 `logs/verify3.sql` 输出（13,380 / 1,931 / 11,855 / HTML 0 / 270 城市）
  - **完成判据**：覆盖 AC-27 全部 Then 条件；全量跑批与自动化用例互补
  - **说明**：卡片原写 `DatasetLoadTest` 断言 COUNT=13,464；改为「容器内 mini xlsx 自动化 + 全量实跑记录」，避免 CI 每次导入 13k 行。
  - **来源**：`spec.md#AC-27`

- [x] **T078** `[AC-27]` `[Phase 3]` `[Size: M]` 实现导入清洗管道并通过 T077：HTML 去标签、学历/经验/薪资归一、`dedupe_key` 生成、行级错误隔离。
  - **文件**：`backend/data-service/src/main/java/cn/njuit/data/application/dataset/DatasetTaxonomy.java`、`ZhilianWorkbookReader.java`、`DatasetImportService.java`、`application/ingest/ImportRow.java`、`application/ingest/IngestApplicationService.java`
  - **依赖**：T077
  - **验证**：`mvn -q -pl data-service -am test` 全绿；幂等重跑新增 0 行；`&lt;div&gt;` 双重编码与末尾未闭合 `<div` 均被清掉（`DatasetTaxonomyTest` 第 3 例）
  - **完成判据**：清洗规则写入 `docs/samples/zhilian-mapping.md`，与 AC-27 一致
  - **说明**：卡片原写 `DatasetImporter`/`FieldNormalizer`，实际按职责拆为 Taxonomy（纯函数）+ Reader（POI）+ Service（编排），复用既有 ingest 准入与追溯链路。
  - **来源**：`spec.md#AC-27`、`db-design.md#6.1-B`

- [x] **T079** `[AC-28]` `[Phase 3]` `[Size: M]` 编写账号新增/停用的集成测试（TDD 红灯）。
  - **文件**：`backend/system-service/src/test/java/cn/njuit/system/system/UserAdminTest.java`（12 例，含 4 例 MockMvc 接口映射）
  - **依赖**：T008、T042
  - **验证**：`mvn -f backend/pom.xml -pl system-service -am test -Dtest=UserAdminTest -Dsurefire.failIfNoSpecifiedTests=false`（JAVA_HOME=JDK21）；首跑逐条失败
  - **完成判据**：覆盖 AC-28 全部 Then——BCrypt 存储、`PERM_GRANT`/`PERM_REVOKE` 审计、逻辑删除与角色收回、重复账号 409、不能停用自己、不能停用最后一个系统管理员、非系统管理员 403、未知用户 404
  - **来源**：`spec.md#REQ-14, AC-28`

- [x] **T080** `[AC-28]` `[Phase 3]` `[Size: M]` 实现系统管理员的账号新增与停用接口，通过 T079。
  - **文件**：`backend/system-service/src/main/java/cn/njuit/system/application/user/{CreateUserCommand,UserAdminService}.java`、`interfaces/web/UserController.java`、`interfaces/web/SystemExceptionHandler.java`
  - **依赖**：T079
  - **验证**：`mvn ... -Dtest=UserAdminTest` → Tests run: 12, Failures: 0, Errors: 0；账号明文不落库；停用幂等不重复审计；`PermissionCache.evict` 使权限即时生效
  - **完成判据**：`POST /users`、`DELETE /users/{id}` 仅 `SYSTEM_ADMIN` 可用；重复账号映射 409 `DUPLICATE`；停用保留历史与审计（INV-06）
  - **说明**：账号删除按 INV-06 与 `audit_log` 外键选择**逻辑删除**（DISABLED + 角色 REVOKED），不做物理删除；`audit_log.event_type` 枚举未扩展，创建/停用分别复用 `PERM_GRANT`/`PERM_REVOKE` 并以 `detail.action` 区分。
  - **来源**：`spec.md#REQ-14, AC-28`、`db-design.md#TABLE-31/33`

- [x] **T081** `[AC-28]` `[Phase 5]` `[Size: M]` 实现前端新增账号弹窗、停用入口与状态列，并通过 Store 测试。
  - **文件**：`frontend/src/components/CreateUserDialog.vue`、`frontend/src/views/UserRoleView.vue`、`frontend/src/stores/userAdmin.ts`、`frontend/src/stores/userAdmin.test.ts`（5 例）、`frontend/src/types/api.ts`、`frontend/src/styles.css`
  - **依赖**：T049、T057、T080
  - **验证**：`pnpm test` 14 个文件 67 例全绿；`pnpm typecheck` 退出码 0；按钮仅 `SYSTEM_ADMIN` 可见，停用需二次确认，当前登录账号按钮禁用
  - **完成判据**：创建成功后选中新账号并提示；停用后就地显示「停用」且角色区只读；错误按 `ApiError` 展示（409 重复账号可读）
  - **说明**：UI 隐藏不是权限边界，后端仍二次校验（AC-21）。
  - **来源**：`spec.md#AC-28`

- [x] **T082** `[AC-29]` `[Phase 3]` `[Size: M]` 编写知识点新增与技能映射的集成测试（TDD 红灯）。
  - **文件**：`backend/curriculum-service/src/test/java/cn/njuit/curriculum/curriculum/KnowledgePointAdminTest.java`（7 例）、`src/main/resources/db/migration/V5__curriculum_kp_catalog.sql`（默认目录扩到 20 个）、`scripts/seed-curriculum.sql`
  - **依赖**：T035、T036
  - **验证**：`mvn -f backend/pom.xml -pl curriculum-service -am test -Dtest=KnowledgePointAdminTest -Dsurefire.failIfNoSpecifiedTests=false`；首跑因 `status` 未回填失败，修正后 7/7 通过
  - **完成判据**：覆盖 AC-29 Then——教师可新增并立即进入课程覆盖、审计员 403、重复编码 409、非法类型 400、初始技能落 `skill_kp`、映射增删、未知知识点 404
  - **来源**：`spec.md#REQ-10, AC-29`

- [x] **T083** `[AC-29]` `[Phase 3]` `[Size: M]` 实现知识点目录新增与技能关联接口，通过 T082。
  - **文件**：`backend/curriculum-service/src/main/java/cn/njuit/curriculum/{application/curriculum,interfaces/web,persistence}/…`、`resources/mapper/KnowledgePointMapper.xml`、`interfaces/web/SkillMappingController.java`、`interfaces/web/RoleGuard.java`、`gateway/…/RouteConfig.java`
  - **依赖**：T082
  - **验证**：`mvn ... -Dtest=KnowledgePointAdminTest` → Tests run: 7；同模块 CoverageTest 9、CaseResourceTest 5 不回归
  - **完成判据**：`POST /knowledge-points` 与 `POST/DELETE /mappings/skill-kp` 仅 `SYSTEM_ADMIN/MAJOR_LEAD/TEACHER`；编码唯一、枚举受控；新增后课程增设/覆盖补充/案例上传立即可选；不新增表
  - **说明**：技能映射只写 `curriculum_db.skill_kp`，不 join `data_db.skill`，避免跨 schema 与测试容器耦合；技能目录继续由 data-service 提供。
  - **来源**：`spec.md#AC-29`、`db-design.md#TABLE-15/16`

- [x] **T084** `[AC-29]` `[Phase 5]` `[Size: M]` 实现前端知识点目录页、新增弹窗与技能关联弹窗，并同步契约文档。
  - **文件**：`frontend/src/views/KnowledgePointView.vue`、`components/{CreateKnowledgePointDialog,SkillMappingDialog}.vue`、`stores/curriculum.ts`、`stores/curriculum.test.ts`（10 例）、`types/api.ts`、`router/index.ts`、`stores/auth.ts`、`layouts/MainLayout.vue`、`spec.md`、`docs/api-contract.md`
  - **依赖**：T055、T083
  - **验证**：`pnpm vitest run src/stores/curriculum.test.ts` 10/10；`pnpm test` 14 文件 71 例；`pnpm typecheck` 退出码 0；`pnpm contract:check` 通过
  - **完成判据**：仅授权角色显示「新增知识点」「关联技能」；新增后列表即时回读；关联技能按差量提交并在课程缺口生效；只读角色看到说明但无写入口
  - **来源**：`spec.md#AC-29`

## 9. 追溯矩阵

### AC → 任务

| AC | 测试任务 | 实现任务 |
|---|---|---|
| AC-01 | T022, T046, T063 | T023, T047, T050 |
| AC-02 | T010, T022, T046, T058 | T011, T023, T047 |
| AC-03 | T012 | T013 |
| AC-04 | T012, T063 | T013 |
| AC-05 | T024, T051 | T025, T051 |
| AC-06 | T024, T051, T063 | T025, T051 |
| AC-07 | T014, T052 | T015, T052 |
| AC-08 | T028, T048, T052 | T029, T048, T052 |
| AC-09 | T014 | T015 |
| AC-10 | T026, T052 | T027, T052 |
| AC-11 | T026, T052 | T027, T052 |
| AC-12 | T020, T031, T063 | T021, T032, T053 |
| AC-13 | T016, T033, T048 | T017, T034, T054 |
| AC-14 | T016, T058 | T017 |
| AC-15 | T018, T033 | T019, T034, T054 |
| AC-16 | T033, T063 | T034 |
| AC-17 | T035, T055 | T036, T055 |
| AC-18 | T018, T039, T064 | T040, T056 |
| AC-19 | T037, T055 | T038, T055 |
| AC-20 | T043, T060, T064 | T044, T057 |
| AC-21 | T041, T061 | T042, T049 |
| AC-22 | T043, T064 | T044, T057 |
| AC-23 | T067 | T068 |
| AC-24 | T069 | T070 |
| AC-25 | T071 | T072 |
| AC-26 | T073 | T074 |
| AC-27 | T077 | T075, T078 |
| AC-28 | T079, T081 | T080, T081 |
| AC-29 | T082, T084 | T083, T084 |

### 表 → 迁移任务

| schema / 表 | 迁移任务 | 服务 |
|---|---|---|
| data_db：TABLE-01..05（V1） | T004 | data-service |
| data_db：TABLE-06..10、13..14、27..30、38（V2） | T005 | data-service |
| ai_db：TABLE-11..12、15..20（V3） | T006 | ai-service |
| curriculum_db：TABLE-21..26（V4） | T007 | curriculum-service |
| system_db：TABLE-31..36（V5）、TABLE-37（V6） | T008 | system-service |
| 全库 38 表校验 | T008（MigrationConstraintTest） | common（测试） |

## 10. 后续 / 待确认任务（不进入当前执行）

| 项 | 原因 | 触发条件 |
|---|---|---|
| 合规采集器接入（TBD-01） | 数据源未定 | 来源清单与授权方式确认后拆分 |
| 全文检索与向量检索（TBD-04、INDEX-38） | 技术选型未决 | 明确检索需求后评估 |
| 细粒度权限矩阵、安全管理员人选（TBD-02/04） | 业务方未确认 | 确认后替换角色级兜底并指定复核人 |
| 角色/权限初始种子数据 | db-design 未覆盖 | 确认初始账号清单后补 V7 迁移（system-service） |
| Word/PDF 报告导出 | 依赖库兼容性未验证 | M5 验证 Excel 导出后评估 |
| 移动端与多语言 | 明确不在首版 | 二期 |
| 容器化部署与备份演练（D9） | 首版单机 Compose 足够 | M6 联调后按需执行 |

## 11. 收尾自检

- [x] 每条测试任务均带 `[AC-*]`（T008/T059/T062 为架构校验，非 AC 测试，已标 `[ARCH-*]`）
- [x] 无 `[Size: L]`；最大为 M
- [x] 依赖无环：Phase N 只依赖同 Phase 前序或更早 Phase
- [x] 文件路径均为相对项目根目录的完整路径
- [x] 29 条 AC 全部有测试任务覆盖（见 §9）
- [x] 7 个 Phase 与 M1–M6 有明确映射（见 §1）
- [x] 38 张表全部有迁移任务（见 §9）
- [x] 后续项未混入当前任务（见 §10）
- [x] 共 84 条任务（T001–T084），T075–T078 为智联数据集字典、入库与验收，T079–T081 为账号新增/停用（AC-28），T082–T084 为知识点自由新增与联动（AC-29）
