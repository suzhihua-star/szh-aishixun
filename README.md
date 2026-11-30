# szh-aishixun — 产业数据库与人才需求预测系统

面向长三角软件和信息技术服务业的产业数据库与人才需求预测系统设计仓库：贯通「产业数据采集 → 岗位与技能分析 → 人才需求预测 → 课程与项目资源 → 分析报告」闭环。

当前阶段：**文档就绪，代码未初始化**（spec / constitution / plan / db-design / tasks 全部为可评审版本）。

## 文档索引

| 文档 | 作用 | 版本 |
|---|---|---|
| [spec.md](spec.md) | 需求、术语、业务不变量（INV-01..10）、SCN / REQ / AC-01..27 / 追溯矩阵 | v0.4 |
| [constitution.md](constitution.md) | 工程原则 P1–P10、技术基线、变更规则、质量门 | v0.1 |
| [plan.md](plan.md) | 5 个部署单元、schema 边界、决策 D1–D9、事务与一致性 | v0.4 |
| [db-design.md](db-design.md) | 38 张表 / 424 字段 / 36 约束 / 44 索引、服务与 schema 归属 | v0.4 |
| [tasks.md](tasks.md) | 78 条任务 T001–T078、7 个 Phase、AC 与表迁移追溯 | v0.4 |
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

按 `tasks.md` 的 Phase 顺序执行：T001–T009 搭多模块骨架与 V1–V6 迁移，T075–T078 灌入智联 2024 数据集并完成 AC-27 验收。

## 说明

本仓库只放设计文档与后续代码；甲方任务书原件、微信传输文件与原型图不在仓库内。
