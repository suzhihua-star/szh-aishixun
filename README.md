# szh-aishixun — 产业数据库与人才需求预测系统

面向长三角软件和信息技术服务业的产业数据库与人才需求预测系统设计仓库：贯通「产业数据采集 → 岗位与技能分析 → 人才需求预测 → 课程与项目资源 → 分析报告」闭环。

当前阶段：**可运行演示**（后端六模块 + 前端 19 个路由；T001–T078 全部完成，后端 137 例 / 前端 37 例 / E2E 2 条通过）。

## 本地运行

```powershell
# 需要 Docker Desktop（MySQL 容器）与 JDK 21（按 8 编译）+ Maven 3.9
powershell -ExecutionPolicy Bypass -File scripts\start-demo.ps1
```

启动后访问 <http://127.0.0.1:5173>，演示账号：`admin / admin123`、`auditor / audit123`、`teacher / teach123`、`analyst / analyst123`。停止用 `scripts\stop-demo.ps1`。

启用 Nacos 服务发现（可选）：`powershell -ExecutionPolicy Bypass -File scripts\start-demo.ps1 -Nacos`，脚本会启动 `nacos-server:2.2.3`（8848/9848）、把四个业务服务注册到 group `NJUIT_INDUSTRY`，并让网关用 `lb://` 路由；Nacos 控制台 <http://127.0.0.1:8848/nacos>（standalone，默认开启鉴权：演示账号 nacos/nacos，仅绑定 127.0.0.1；可用 `NACOS_AUTH_TOKEN`、`NACOS_AUTH_IDENTITY_KEY/VALUE` 覆盖，生产环境务必改成随机值）。

接入 MiMo（可选，AI 抽取/归一/报告）：

```powershell
# 1) 实时模式：把密钥放进当前会话（不要写进文件或仓库）
$env:MIMO_API_KEY='sk-...'
# 启动时让 ai-service 用 MiMo 适配器（默认 stub 不联网）
$env:AI_PROVIDER='mimo'
powershell -ExecutionPolicy Bypass -File scripts\start-demo.ps1 -SkipBuild

# 2) 存量回填（Batch，云端执行，可关机）
python scripts\mimo_batch_export.py --all --out logs\mimo-batch-input.jsonl
python scripts\mimo_batch_submit.py --file logs\mimo-batch-input.jsonl
python scripts\mimo_batch_fetch.py --wait
python scripts\mimo_batch_writeback.py --apply   # 结果以 PENDING 进「待复核」
```

提示词只在 `docs/prompts/ai-business-prompts.md` 维护（P1 + P7），脚本按版本读取；结果落库带 `prompt_version`/`model_version`/`input_hash`，可回放。

## 文档索引

| 文档 | 作用 | 版本 |
|---|---|---|
| [spec.md](spec.md) | 需求、术语、业务不变量（INV-01..10）、SCN / REQ / AC-01..27 / 追溯矩阵 | v0.5 |
| [constitution.md](constitution.md) | 工程原则 P1–P10、技术基线、变更规则、质量门 | v0.1 |
| [plan.md](plan.md) | 5 个部署单元、schema 边界、决策 D1–D9、事务与一致性 | v0.5 |
| [db-design.md](db-design.md) | 38 张表 / 424 字段 / 36 约束 / 44 索引、服务与 schema 归属 | v0.4 |
| [tasks.md](tasks.md) | 78 条任务 T001–T078、7 个 Phase、AC 与表迁移追溯 | v0.5 |
| [docs/api-contract.md](docs/api-contract.md) | 路由骨架、错误码、核心 DTO | — |
| [docs/prompts/ai-business-prompts.md](docs/prompts/ai-business-prompts.md) | 7 段 AI 提示词与 JSON 输出契约（唯一来源） | v1.0.0 |
| [AGENTS.md](AGENTS.md) | 给 AI 编码代理的项目约定与真相源加载顺序 | — |

## 关键设定

- **范围**：长三角（江苏、浙江、上海、安徽）× 软件和信息技术服务业 × 软件工程相关专业。
- **规模**：首期导入智联招聘数据库 2024（13,464 行 × 19 列，2024-03-28～09-29；企业 1,931、岗位 8,769）；CnOpenData 325 条作为补充样本；预测深度 1–2 年、年度滚动。
- **架构**：gateway / system-service / data-service / ai-service / curriculum-service 五个部署单元，各独占 schema，单机 Docker Compose。
- **技术栈**：Java 8 + Spring Boot 2.7.18 + Spring Cloud Alibaba 2021.0.5.0 + MyBatis + MySQL 8.0 + Flyway；Vue 3 + TypeScript + Vite 5；Nacos + XXL-Job + OpenFeign（首版不引 MQ）。
- **合规底线**：只有完成授权登记的来源可入库（INV-07）；个人信息只做最小化、联系电话等不落库；预测只给数值 + 区间 + 方法说明。

## 下一步

按 `tasks.md` 的 Phase 顺序继续：T055（课程覆盖与案例资源页）→ T056（年度建议页）→ T057（审计与用户角色页）→ T058–T078（错误文案、契约同步、E2E 与数据集导入等补强）。

## 说明

本仓库只放设计文档与后续代码；甲方任务书原件、微信传输文件与原型图不在仓库内。
