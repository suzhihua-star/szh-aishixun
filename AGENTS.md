# AGENTS.md — 项目核心配置

> 给 AI 编码代理的项目约定。需求、方案、表结构各自下沉到对应文档；这里只保留「每一轮都要遵守的约定」和「遇到什么情况去读什么」。

## 1. 项目定位

**产业数据库与人才需求预测系统**：面向长三角（江苏、浙江、上海、安徽）软件和信息技术服务业，贯通「产业数据采集 → 岗位与技能分析 → 人才需求预测 → 课程与项目资源 → 分析报告」闭环，支撑软件工程专业（含 AI 协同开发方向）的年度动态调整。

系统不是单一数据库或单一预测工具，而是「数据底座 + AI 分析能力 + 教学资源 + 年度服务」的教学科研支撑平台。

## 2. 真相源与加载顺序

- `spec.md` — 需求、术语、业务不变量、验收标准。**开工前、改业务规则前、判定「算不算完成」前**必读；术语表与 SCN / REQ / AC / INV 编号以它为准。
- `constitution.md` — 工程原则、技术基线、变更规则与质量门。**引入依赖、判定「什么算合格」、改治理方式前**读它。
- `plan.md` — 架构分层、模块边界、关键决策、事务边界、验收路径。**拆模块、改数据流、定事务边界前**读它。
- `docs/api-contract.md` — 路由骨架、错误码、核心 DTO。**定接口、改字段前**读它；实现以代码与 `docs/api/contract.json` 为准。
- `db-design.md` — 表结构、字段、索引、约束、服务与 schema 归属。**写实体、迁移、SQL、加跨服务引用前**读它。
- `tasks.md` — 原子任务、依赖与完成判据。**领任务、回报进度前**读它。
- `docs/prompts/ai-business-prompts.md` — AI 提示词、JSON 输出契约与版本。**改抽取/预测/建议/报告提示词前**读它；提示词正文只在该文件维护。

冲突裁决：需求冲突以 `spec.md` 为准；技术方案冲突以 `plan.md` 为准；工程原则与质量门以 `constitution.md` 为准。任何方案都不得违反 `spec.md` 第 6 节的业务不变量。

甲方任务书《AI实战项目需求》原件存于微信文件目录、路径易变，不作为真相源；要点已固化进 `spec.md` 与本文 §4、§5。

## 3. 硬约束（逐条对应 spec 不变量）

- **数据准入**：只有完成授权登记的来源可入库；未登记来源整批拒绝并留痕（INV-07）。新增采集器、导入模板、抓取脚本，先过这一关。
- **来源追溯**：每条正式数据必须携带来源、导入批次、导入时间与操作人（INV-01）。
- **审计只读**：日志 append-only，任何角色不可改删；审计员的访问行为本身同样记录（INV-02）。
- **AI 分级**：关键字段未经人工复核不进入统计；低风险字段达到置信度阈值后生效，并记录置信度与模型版本（INV-04）。
- **预测表述**：输出「数值 + 区间 + 方法说明 + 模型版本 + 输入快照」；样本不足时只给趋势或标注「仅供参考」（INV-03、RSK-04）。
- **版本留存**：数据被覆盖或删除时保留历史版本，不物理丢弃（INV-06）。
- **建议可溯**：每条专业调整建议可回溯到具体数据与预测结果（INV-05）。
- **导入幂等**：同一来源的同一文件只入库一次，重复提交返回既有批次（INV-08）。
- **隔离不统计**：隔离与待补全数据不进入统计、预测与建议（INV-09）。
- **覆盖双人复核**：覆盖导入须安全管理员复核，复核前原数据不变（INV-10）。
- **个人信息最小化**：只保存岗位层面数据；个人简历、联系方式等个人信息不落库、不展示。

## 4. 技术栈（甲方建议，实施以校内环境为准）

| 层次 | 选型 |
|---|---|
| 前端 | Vue 3 + TypeScript + ECharts / AntV G2 |
| 后端 | Java 8 + Spring Boot 2.7.18 + Spring Cloud Alibaba 2021.0.5.0 |
| 服务形态 | 5 个部署单元：gateway / system / data / ai / curriculum（详见 `plan.md` §2） |
| 注册与配置 | Nacos 2.2.x；服务间 OpenFeign |
| 存储 | MySQL 8.0，按服务 4 个 schema（见 `db-design.md` §4.1）+ Redis |
| 异步 | XXL-Job 2.4 + DB 任务表（首版不引 MQ） |
| AI 能力 | 统一大模型 API 网关 + `PromptRegistry`，提示词见 `docs/prompts/` |
| 部署 | Docker Compose + Nginx，校内本地化 |

接口统一 RESTful（`/api/v1`），统一响应体与错误码；报告与报表支持 Word / PDF / Excel 导出。

## 5. 角色与权限

三员分立：**系统管理员 / 安全管理员 / 审计员**，关键操作双人复核。业务角色：**专业负责人、教师、数据分析员**。细粒度权限矩阵见 `spec.md` 第 4 节，评审人待确认（TBD-02）。

## 6. 工程约定

- **编号即契约**：提交信息、PR 描述、测试名称引用 `REQ-xx` / `AC-xx` / `INV-xx`，让追溯关系落在代码里。
- **AC → 测试**：每条 AC 至少 1 个自动化测试，测试名含对应 AC 编号。
- **规则先行**：改业务规则先改 `spec.md` 的 REQ / AC，再改代码；代码里不出现与 spec 不一致的隐式规则。
- **注释写「为什么」**：解释取舍与约束，不重述代码在做什么。
- **报告可复现**：预测、统计与审计报表必须能由「输入快照 + 模型版本 + 参数」重跑得到。
- **单次改动聚焦**：一次提交解决一个 REQ 或一个 AC，不做顺手重构。

## 7. 目录约定（待初始化）

```
backend/
  common/            公共库（响应体、错误码、AuditClient、TraceId、幂等）
  gateway/           网关（路由、JWT、限流、TraceId）
  system-service/    账号/角色/权限/复核单/审计
  data-service/      来源/批次/主数据/技能/版本/质量/统计/建议
  ai-service/        抽取/预测/预警/评估
  curriculum-service/课程/知识点/映射/案例
  contract-test/     跨服务契约测试
frontend/            Vue 3 + Vite
docs/                设计文档（含 api-contract.md、prompts/）
deploy/              Docker Compose、Nginx 配置
```

构建：后端 Maven，前端 pnpm。

## 8. 当前状态

- 文档：`spec.md` v0.5（6 角色 / 10 条 INV / AC-01..27）、`constitution.md` v0.1、`plan.md` v0.5（微服务、轻量）、`db-design.md` v0.6（39 表 / 4 schema）、`tasks.md` v0.5（T001–T078 全部完成）、`docs/api-contract.md`、`docs/prompts/ai-business-prompts.md` v1.0.0、`docs/release-checklist.md`。
- 代码：common / gateway / system / data / ai / curriculum 六模块已可运行；后端 137 例（33 个测试类）、前端 37 例测试通过；`scripts/start-demo.ps1` 一键起 MySQL 容器、五个服务、Vite。
- 本机演示端口：网关 18080（8080 被其他服务占用）、system 8081、data 8082、ai 8083、curriculum 8084、前端 5173；前端开发代理默认 `http://127.0.0.1:18080`（`.env.development`，可用 `VITE_PROXY_TARGET` 覆盖）。
- 首期数据为智联招聘数据库 2024（13,464 行 × 19 列，2024-03-28～09-29），已全量入库为 13,380 条招聘需求 / 1,931 家企业 / 11,855 个岗位 / 270 个城市（batch IMP202612032004590001）；看板数字读自 `/api/v1/postings/overview`。预测按 1–2 年、不补造数据。
- 服务发现（可选）：`scripts\start-demo.ps1 -Nacos` 启动 Nacos 2.2.3（默认开启鉴权，演示账号 nacos/nacos，仅绑定 127.0.0.1），四业务服务注册到 group `NJUIT_INDUSTRY`，网关用 `lb://` 路由；默认不带 `-Nacos` 时仍走 8081–8084 静态地址。
- AI 接入（可选）：AI_PROVIDER=mimo + MIMO_API_KEY 启用 MiMo 实时抽取/归一（缺省 stub 不联网）；存量回填用 scripts/mimo_batch_export.py → mimo_batch_submit.py → mimo_batch_fetch.py → mimo_batch_writeback.py（Batch 云端执行，结果 PENDING 进待复核）。
- 待办：无（T001–T078 全部完成）；浏览器 E2E（`pnpm e2e`，系统 Edge）与发布门禁见 `docs/release-checklist.md`。
