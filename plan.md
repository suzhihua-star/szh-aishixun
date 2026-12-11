# plan.md — 技术实施方案

| 项 | 内容 |
|---|---|
| 状态 | 草案（v0.6 修订，待评审） |
| 日期 | 2026-12-11 |
| 版本 | v0.7（v0.2 微服务化，v0.3 轻量化，v0.4 接入智联招聘 2024 数据集 13,464 条，v0.5 开发代理默认端口与登录链路修复，v0.6 账号新增/停用 AC-28，v0.7 知识点自由新增与映射 AC-29） |
| 关联 | spec.md v0.6、db-design.md v0.4、constitution.md v0.1、tasks.md |
| 下游 | docs/api-contract.md（接口骨架）、docs/prompts/ai-business-prompts.md（AI 提示词资产） |

> B1 已裁决（2026-11-27）：首版交付规格、原型与可运行实现，按 `tasks.md` 的 7 个 Phase 执行。

## 1. 上下文与关键决策

系统按「数据底座 → 技能分析 → 需求预测 → 课程与建议 → 审计」闭环组织，技术形态为**按业务域拆分的微服务**：每个服务独占 schema、独立部署、独立迁移。

| 编号 | 决策 | 内容 | 理由 |
|---|---|---|---|
| D1 | 服务拆分 | 5 个部署单元：gateway / system-service / data-service / ai-service / curriculum-service | 与业务域、权限域、AI 能力域对齐；AI 与数据可独立扩缩容 |
| D2 | 数据边界 | 每服务独占 schema（4 个业务库 + 网关无库）；跨服务禁止直连他库、禁止跨库 JOIN | 边界即数据库边界，避免共享库演化成分布式单体 |
| D3 | 服务通信 | 同步用 OpenFeign（内部接口 `/internal/**`）；异步长任务写 DB 任务表并由 XXL-Job 轮询推进；首版不引 MQ | 13,464 条量级下消息中间件收益低于运维成本 |
| D4 | 持久层 | MyBatis 显式 SQL；Flyway 按服务独立迁移（V1–V5 按域拆分） | SQL 可控、迁移与发布同批次 |
| D5 | 认证鉴权 | Spring Security + JWT；gateway 统一验签与身份透传，服务内二次鉴权 | 单点校验 + 纵深防御 |
| D6 | AI 能力 | 统一 `AiGateway` 端口 + `PromptRegistry`；提示词与 JSON 契约只在 `docs/prompts/ai-business-prompts.md` | 模型可切换、提示词可版本化重放（AC-26） |
| D7 | 可观测 | TraceId 由 gateway 生成，Feign 透传；日志结构化 | 跨服务排障 |
| D8 | 一致性 | 本地事务 + 状态机 + 幂等键 + 定时对账；不引入分布式事务框架 | 万级以内 2PC/Seata 成本大于收益 |
| D9 | 部署形态 | 单机 Docker Compose：5 服务 + 1 个 MySQL（4 schema）+ Nacos + XXL-Job + Nginx；不分区、不上 ES/向量库 | 轻量、可复现，教学演示足够 |
| D-11 | 服务发现 | Nacos 2.2.3 standalone（`-Nacos` 启动），默认开启鉴权（demo 账号 nacos/nacos，可用 `NACOS_AUTH_TOKEN`/`NACOS_AUTH_IDENTITY_*` 覆盖），SCA 2021.0.5.0 discovery，group `NJUIT_INDUSTRY`；网关路由 `lb://<service>`；关闭 SCA 自动注册，改由 common 的 `NacosSelfRegistrationConfiguration` 后台重试注册 | nacos-client 2.2.0 在容器映射端口上的首次 gRPC 握手与 Spring Cloud 注册时机存在竞争，重试可避免中间件抖动放大为启动失败 |
| D-12 | AI 接入 | 走小米 MiMo 的 OpenAI 兼容接口（`mimo-v2.6-flash` 做抽取/归一，`mimo-v2.6-pro` 留给报告）；`AI_PROVIDER=mimo` 时启用 `MimoAiGatewayAdapter`，缺省仍为 `stub`；存量回填用 Batch API（`/files` + `/batches`，云端执行，提交后可关机），再由 `scripts/mimo_batch_writeback.py` 写回 `extract_result`/`job_skill`（PENDING，走人工复核）；向量检索按需用本地 bge-small-zh ONNX，不引入外部 embedding 服务 | 直接把 13,380 条岗位塞进实时接口既慢又贵；Batch 五折且可离线跑，回写仍遵守 INV-04（关键字段 PENDING 复核）与 AC-26（提示词版本/模型版本/输入指纹可重放） |

否决记录：共享单库多服务（边界失效）、单体应用（与甲方约定不符）、Seata AT（运维与性能成本）、服务间直连他库（破坏 D2）、RocketMQ 事件总线（首版否决：任务表 + XXL-Job 足够）。

## 2. 服务划分与模块边界

| 服务 | 端口 | 职责 | schema | 表（db-design 编号） |
|---|---|---|---|---|
| gateway | 8080 | 路由、JWT 验签、限流、TraceId、伪造头剥离 | 无 | — |
| system-service | 8081 | 账号、角色、权限、复核单、审计日志与报表 | system_db | 31–36 |
| data-service | 8082 | 来源、批次、企业、岗位、招聘、技能、岗位技能、版本、质量、统计、建议、区域字典 | data_db | 01–10、13–14、27–30、38 |
| ai-service | 8083 | 抽取任务与结果、预测模型/快照/结果、预警、评估 | ai_db | 11–12、15–20 |
| curriculum-service | 8084 | 课程、知识点、课程/技能映射、案例资源 | curriculum_db | 21–26 |

- 服务发现（可选）：`scripts\start-demo.ps1 -Nacos` 启动 Nacos 2.2.3（8848/9848），五个服务注册到 group `NJUIT_INDUSTRY`；网关激活 `nacos` profile 后路由改用 `lb://system-service|data-service|ai-service|curriculum-service`。
- 公共库 `backend/common`（不部署）：统一响应体、错误码、`CurrentUser`、`AuditClient`、`IdempotencyKey`、TraceId 拦截器。
- 服务内分层：`interfaces`（web/internal）→ `application` → `domain`；`infrastructure` 实现端口并被 domain 依赖。
- 调用矩阵：gateway → 全部（仅路由）；data → system（审计、复核单）；ai → data（岗位与技能只读）、system（审计）；curriculum → data（技能）、ai（预测）、system（审计）；system → 无业务依赖。
- 服务间只传输 DTO，不传实体；内部接口 `/internal/**` 仅服务账号可调，网关不暴露。
- 状态机（导入批次，跨服务不改语义）：

```mermaid
stateDiagram-v2
    [*] --> PENDING: 提交采集/导入
    PENDING --> VALIDATING: 开始校验
    VALIDATING --> REJECTED: 致命错误(整批回滚)
    VALIDATING --> REVIEWING: 覆盖导入/低置信度
    REVIEWING --> REJECTED: 复核驳回
    REVIEWING --> APPLYING: 复核通过
    VALIDATING --> APPLYING: 无需复核
    APPLYING --> APPLIED: 本地事务成功
    APPLYING --> FAILED: 落库失败(可重试)
    APPLIED --> ROLLED_BACK: 回滚(逻辑失效)
```

## 3. 前后端边界与接口契约

- 前端只访问 gateway 的 `/api/v1/**`；不得直连服务端口。
- 页面路由与 REST 骨架见 `docs/api-contract.md`；本文件不重复接口清单。
- 统一响应体 `{code,message,data,traceId}`；错误码段位：`0` 成功、`1xxx` 参数、`2xxx` 权限、`3xxx` 业务规则、`4xxx` 依赖失败、`5xxx` 系统。
- 前端不得依赖服务内部字段；DTO 变更须同步 api-contract 与契约测试。
- 5 条联动约束（不变）：① 批次号唯一且全链路可查；② 预测结果必须带区间与方法版本；③ 审计只读且导出行为被记录；④ 关键字段复核前不出现在统计接口；⑤ 建议必须带证据链。

## 4. 事务、并发与一致性

| # | 场景 | 事务与边界 | 幂等 / 失败处理 |
|---|---|---|---|
| 1 | 导入确认（data） | 本地事务：批次+主数据+版本+质量问题 | 幂等键 `source_file_hash`（文件名+大小+摘要）；重复→返回既有批次（AC-23） |
| 2 | 覆盖导入复核（system+data） | 复核单在 system_db；通过后 data 本地事务生效 | 状态机 `PENDING_REVIEW→APPROVED→APPLIED`；发起人≠复核人（AC-25） |
| 3 | 抽取结果复核（ai） | 本地事务写结果与复核状态，发 `ExtractReviewed` | `task_id` 幂等；失败转人工，不写半成品 |
| 4 | 预测发布（ai） | 本地事务绑定快照/结果/评估；结果不可变 | `forecast_no` 唯一；重跑生成新版本 |
| 5 | 建议评审（data） | 本地事务写建议与评审记录，证据链同事务 | `proposal_no` 唯一；评审驳回保留历史版本 |
| 6 | 审计写入（system） | `REQUIRES_NEW` 独立事务；Feign 同步调用 | 审计写失败→主操作 503 回滚（INV-02） |
| 7 | 权限变更（system） | 双人复核 + 变更即时生效；Redis 广播失效 | 复核单号幂等；缓存 5 分钟内自愈 |
| 8 | 批次回滚（data） | 状态机 + 逻辑失效，不物理删除（INV-06） | 回滚键 `batch_no`；已回滚再回滚直接返回 |

- 跨服务失败：不重试写操作本身，由 XXL-Job 对账扫描长时间中间态（>30 分钟）标记 `FAILED` 并告警；补偿只做状态推进与通知。
- 异步：长任务写入 DB 任务表（`extract_task`、`forecast_snapshot.status`），XXL-Job 轮询推进；跨服务通知走 Feign 幂等接口，不做全局顺序依赖。
- 热点：统计快照按 `(region, period)` 预聚合，读多写少；抽取/预测为异步任务，接口只返回任务号。

### 4.1 预测与评估实现要点（REQ-07 / REQ-08 / REQ-09）

- **模型**：`LINEAR`（本地 OLS 趋势 + 残差区间）、`HOLT`（阻尼趋势，α/β/φ 网格取最小 SSE）、`AUTO`（LINEAR 与 HOLT 分别滚动回测，按 WAPE 并比 MAE 选优）、`MIMO`（外部 API，需配置密钥；批量逐对象调用、每维上限 5 个，不写回测指标、不生成预警）；样本门槛统一 30 期，MIMO 为 12 期。
- **批量维度**：JOB / SKILL 跨城市汇总月度热度（同周期多快照先按最新快照去重），REGION 使用 `POSTING_TREND`；年值 = 未来 12 个月预测合计，95% 区间由残差 √12 放大并随预测年递增；样本 <30 只输出趋势参考，<12 跳过。
- **评估**：rolling holdout（≥24 期留 6、≥14 期留 4、其余留 2），WAPE = Σ|误差| / Σ实际值，MAE/RMSE 按留出期数加权，仅纳入样本充足对象；没有可回测对象时返回空评估、不写 0 误差；结果写 `forecast_eval` 并回写 `forecast_model.eval_metric`。
- **预警**：每个实体只取首年结果，\|增速\| ≥ 阈值（默认 20%，请求可覆盖）才生成；JOB_DEMAND_RISE / JOB_DEMAND_FALL、SKILL_SURGE / SKILL_DECLINE，样本不足不预警。
- **复算**：同快照按已存 `forecast_input_series` 重跑，写 `recompute_value` / `recompute_diff`，不改发布值（AC-16）。
- **前端**：单面板同时呈现区域、岗位、技能三块预测，不再用维度 tab；一次「发起三维批量预测」顺序生成三个快照，各块独立排行、评估与单行趋势，排行按预测年值降序；趋势图按真实月份定位、缺月不连线，预测点换算为「年均月需求」（年值 ÷ 12）。

## 5. 验收路径（AC → 测试）

测试路径 = `backend/<service>-service/src/test/java/cn/njuit/<svc>/<module>/<Class>.java`；下表「测试类」列省略前缀，只写 `<module>/<Class>`，服务列给出 `<service>`。契约测试在 `backend/contract-test/`。

| AC | 测试类（前缀 B） | 服务 |
|---|---|---|
| AC-01 | data/ingest/BatchProvenanceTest | data |
| AC-02 | data/ingest/SourceAuthorizationTest | data |
| AC-03 | data/ingest/DuplicateMergeTest | data |
| AC-04 | data/ingest/MissingFieldTest | data |
| AC-05 | data/ingest/RecordTraceTest | data |
| AC-06 | data/masterdata/RecordVersionTest | data |
| AC-07 | ai/extract/ExtractionLevelTest | ai |
| AC-08 | ai/extract/KeyFieldReviewTest | ai |
| AC-09 | ai/extract/LowRiskAutoApplyTest | ai |
| AC-10 | ai/extract/SkillCorrectionTest | ai |
| AC-11 | data/masterdata/SkillAliasMergeTest | data |
| AC-12 | data/analysis/HeatTraceTest | data |
| AC-13 | ai/forecast/ForecastOutputTest | ai |
| AC-14 | ai/forecast/InsufficientDataTest | ai |
| AC-15 | ai/forecast/AlertExplainTest | ai |
| AC-16 | ai/forecast/ForecastRecomputeTest | ai |
| AC-17 | curriculum/CourseCoverageTest | curriculum |
| AC-18 | data/proposal/ProposalTraceTest | data |
| AC-19 | curriculum/CaseSearchTest | curriculum |
| AC-20 | system/audit/AuditorReadOnlyTest | system |
| AC-21 | system/auth/ForbiddenAccessTest | system |
| AC-22 | system/audit/AuditExportTest | system |
| AC-23 | data/ingest/FileIdempotencyTest | data |
| AC-24 | data/analysis/QuarantineExcludedTest | data |
| AC-25 | system/review/OverwriteReviewTest | system+data |
| AC-26 | ai/extract/PromptVersionReplayTest | ai |
| AC-27 | data/ingest/DatasetLoadTest | data |
| AC-28 | system/UserAdminTest | system |
| AC-29 | curriculum/KnowledgePointAdminTest | curriculum |

## 6. 里程碑与风险

| 里程碑 | 范围 | 完成判据 |
|---|---|---|
| M1 基座 | common、gateway、Nacos、Feign 骨架、CI、Flyway 基线 | 5 服务可启动，网关路由通，冒烟通过 |
| M2 系统域 | 账号/角色/权限/审计/复核单 | AC-20/21/22/25/28 通过 |
| M3 数据域 | 来源/批次/主数据/版本/质量/统计 | AC-01..06、11、12、23、24 通过 |
| M4 AI 域 | 抽取/复核/预测/预警/评估 | AC-07..10、13..16、26 通过 |
| M5 课程与建议 | 映射/课程/知识点/案例/建议 | AC-17、18、19、29 通过 |
| M6 联调交付 | 端到端、压测、导出、部署 | 29 条 AC 全绿，部署文档可复现 |

| 风险 | 说明 | 对策 |
|---|---|---|
| R1 | 5 服务运维复杂度高于单体 | 单机 Docker Compose + 统一脚本；先跑通再谈扩容 |
| R2 | 跨服务一致性与补偿 | 状态机 + 幂等键 + 对账任务；不做分布式事务 |
| R3 | 定时任务与任务表依赖 | XXL-Job 单机部署；任务表轮询可手工重放 |
| R4 | AI 成本与限流 | 异步排队、提示词缓存、单次批量抽取 |
| R5 | Java 8 与 SCA 版本兼容 | 锁定 Boot 2.7.18 + SCA 2021.0.5.0，依赖统一由父 POM 管 |
| R6 | 数据合规（RSK-01） | 采集器与导入先过 INV-07 准入闸 |
| R7 | 测试数据不足 | Testcontainers + 种子数据脚本 |
| R8 | 网关单点 | 首版单实例，Nginx 前置；扩容时 gateway 水平扩展 |
| R9 | 服务拆分过早 | 域内保持单模块，先边界后拆分；拒绝为拆而拆 |

## 提交前自检

- [x] 服务边界与 db-design 的 schema 归属一致，无跨库 JOIN
- [x] 状态机、事务表、幂等键与 spec 的 INV-01..10 逐条对应
- [x] 29 条 AC 均有测试类与归属服务
- [x] 接口清单不在本文重复（指向 docs/api-contract.md）
- [x] 提示词契约不在本文重复（指向 docs/prompts/ai-business-prompts.md）
- [x] Java 8 相关约束指向 constitution.md，不重复
