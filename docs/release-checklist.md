# 发布前检查（T066）

> 检查日期：2026-12-04 · 代码基线：`6e5dcd4`（本次提交前）· 环境：本机 Docker Desktop + MySQL 8.0.36 容器 + JRE 8

## 1. 门禁结果

| # | 检查项 | 命令 | 结果 |
|---|--------|------|------|
| 1 | 契约同步（前后端 DTO） | `node frontend/scripts/check-contract.mjs` | ✅ 10 个 DTO、版本 1.0.0，一致（exit 0） |
| 2 | 后端全量测试 | `mvn -f backend/pom.xml test` | ✅ 33 个测试类、134 例，0 失败 0 错误 |
| 3 | 前端类型检查 | `pnpm typecheck` | ✅ exit 0 |
| 4 | 前端单元测试 | `pnpm test` | ✅ 37 例（9 文件） |
| 5 | 前端构建 | `pnpm build` | ✅ 通过 |
| 6 | 迁移可重放 | 每轮测试容器 Flyway 全量执行；`scripts/reset-db.sql` + `start-demo.ps1` | ✅ 四个 schema（system/data/ai/curriculum，含 38 表 + 视图 + 审计算触发器）可从零重建 |
| 7 | 权限矩阵（35 格） | `pnpm test`（guards.test.ts）+ `docs/ops/permission-matrix.md` | ✅ 5 角色 × 7 动作：允许 22 / 拒绝 13，逐格断言 |
| 8 | 审计失败阻断 | `mvn -pl system-service -Dtest=AuditFailClosedTest test` | ✅ 2 例：503 + 业务 0 新增 + 告警含 traceId |
| 9 | TraceId 贯通 | 固定 `X-Trace-Id` 登录，查响应头 / gateway 日志 / 服务日志 / `audit_log.request_id` | ✅ 四处一致（`trace-e2e-0003` 实测） |
| 10 | 每日巡检 | `mvn -pl system-service -Dtest=InspectionJobTest test` | ✅ 2 例：孤儿版本、卡住批次、长期预测各命中并通过审计可查 |

| 11 | 浏览器 E2E | `pnpm e2e`（系统 Edge，Playwright） | ✅ 2 条：`T063 主链路`（导入→追溯→复核→统计→预测页）、`T064 建议与审计`（依据链→评审→导出→越权拦截），共 4.2s 通过 |

## 2. 验收标准覆盖

- 27 条 AC 均已在 `tasks.md` §9 矩阵登记，对应测试/联调证据见各任务卡。
- 本轮补强的 4 条：AC-23（导入幂等策略）、AC-24（隔离不统计，含 `v_eligible_job_skill`）、AC-25（覆盖导入双人复核，system ↔ data 回调）、AC-26（提示词版本注册与重放查询）。

## 3. 已知偏差（明示，不隐藏）

| 偏差 | 影响 | 处理 |
|---|---|---|
| 后端权限码仅接入 review/audit 三类 | `masterdata_view`、`stat_view`、`import_manage`、`forecast_publish` 仅前端拦截 + 角色数据 | 规划在 T062 后续迭代接入（见 permission-matrix §4） |
| 企业/岗位复用键为「名称 + 来源」 | 同名不同企业可能合并 | 已在数据集导入中验证 1,931 家与画像一致；后续引入统一社会信用代码优先匹配 |
| `record_version` 为多态引用、无外键 | 极端情况可能产生孤儿行 | T065 每日巡检按 `ORPHAN_VERSION` 告警 |

## 4. 演示与回滚

- 启动：`powershell -NoProfile -ExecutionPolicy Bypass -File scripts/start-demo.ps1`
- 停止：`scripts/stop-demo.ps1`（保留数据）
- 重置数据：`scripts/reset-db.sql`（清四库）后重新启动，再执行种子脚本
- 端口：网关 18080、system 8081、data 8082、ai 8083、curriculum 8084、前端 5173

## 5. 结论

**可进入内部演示与评审**；正式验收前建议确认权限码后端接入范围（其余门禁与 E2E 均已通过）。

## 12. Nacos 服务发现联调（可选部署）

- [x] `scripts/start-demo.ps1 -Nacos` 启动 Nacos 2.2.3，四业务服务注册到 group `NJUIT_INDUSTRY`（2026-12-07 验证）
- [x] 网关 `lb://` 路由经 5173/18080 登录成功，`/postings/overview`、`/courses` 返回 `code=0`
- [x] Nacos 鉴权默认开启：未带 accessToken 的 `/nacos/v1/ns/service/list` 返回 403，登录 `nacos/nacos` 后可见 4 个服务（2026-12-07）
