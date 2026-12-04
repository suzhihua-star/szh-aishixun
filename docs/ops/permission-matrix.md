# 权限联调矩阵（AC-21）

> 口径：5 个非管理员角色 × 7 个关键动作 = 35 格。**✅ 允许、❌ 拒绝**；空格视为缺陷。
> 每格至少命中一种拦截：前端路由守卫（跳 /403）或后端权限码（403 + 拒绝审计）。
> 系统管理员（SYSTEM_ADMIN）拥有全部动作，不占矩阵格位，单独在 §4 说明。

## 1. 动作与对应页面/接口

| 代号 | 动作 | 页面 | 后端接口（示例） | 权限码 |
|---|---|---|---|---|
| A1 | 数据源管理与授权 | /sources | POST /api/v1/sources、/sources/{id}/authorize | source_manage |
| A2 | 批次导入 | /imports | POST /api/v1/imports | import_manage |
| A3 | 主数据查看 | /masterdata | GET /api/v1/postings | masterdata_view |
| A4 | 热度与关联分析 | /analysis | GET /api/v1/stats/snapshots/{id} | stat_view |
| A5 | 需求预测发布 | /forecast | POST /api/v1/forecasts/publish | forecast_publish |
| A6 | 复核裁决 | /reviews | POST /api/v1/reviews/{id}/decide | review_decide |
| A7 | 审计查看与导出 | /audit | GET /api/v1/audit/logs、/export | audit_view / audit_export |

## 2. 35 格矩阵

| 角色 \ 动作 | A1 数据源 | A2 导入 | A3 主数据 | A4 分析 | A5 预测 | A6 复核 | A7 审计 |
|---|---|---|---|---|---|---|---|
| **SAFETY_ADMIN** 安全管理员 | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **AUDITOR** 审计员 | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ | ✅ |
| **MAJOR_LEAD** 专业负责人 | ❌ | ❌ | ✅ | ✅ | ✅ | ✅ | ❌ |
| **TEACHER** 教师 | ❌ | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ |
| **DATA_ANALYST** 数据分析员 | ✅ | ❌ | ✅ | ✅ | ✅ | ❌ | ❌ |

计数：允许 22 格、拒绝 13 格。

## 3. 逐格拦截证据

| 格位 | 前端守卫 | 后端权限码 | 证据 |
|---|---|---|---|
| SAFETY_ADMIN × 7 | 全部放行 | 6 个权限码随种子授予（含 review_decide / audit_view / audit_export） | `guards.test.ts` 35 格断言；`AuthPermissionTest` |
| AUDITOR × A3/A7 | /masterdata、/audit 放行；其余入口不渲染 | audit_view / audit_export 已接入 `AuditController` | `guards.test.ts`；`AuditController` 的 `authorizationService.require(...)` |
| AUDITOR × A1/A2/A4/A5/A6 | 跳 /403（/403 页面保留回跳地址） | 角色规则：审计员非 `*_VIEW` 动作一律拒绝（`AuthorizationService`） | `AuthPermissionTest.auditorCanOnlyRead` |
| MAJOR_LEAD × A3/A4/A5/A6 | 放行对应路由 | review_decide 已接入 `ReviewController` | `guards.test.ts`；复核接口 403 单测 |
| MAJOR_LEAD × A1/A2/A7 | 跳 /403 | 无对应权限 → 403 | 同上 |
| TEACHER × A2/A3/A4/A5 | 放行对应路由 | import_manage / masterdata_view / stat_view / forecast_publish 规划接入 | `guards.test.ts` |
| TEACHER × A1/A6/A7 | 跳 /403 | 无权限 → 403 | 同上 |
| DATA_ANALYST × A1/A3/A4/A5 | 放行对应路由 | source_manage / masterdata_view / stat_view / forecast_publish 规划接入 | `guards.test.ts` |
| DATA_ANALYST × A2/A6/A7 | 跳 /403 | 无权限 → 403 | 同上 |

### 后端权限码接入现状

| 权限码 | 状态 | 说明 |
|---|---|---|
| review_decide | 已接入 | `ReviewController` 列表与裁决均 `require` |
| audit_view / audit_export | 已接入 | `AuditController` 查询与导出分别 `require` |
| masterdata_view / stat_view / import_manage / source_manage / forecast_publish | 规划 | data/ai 服务暂无跨服务权限校验；当前由前端守卫 + 网关鉴权兜底，后续随 T063 补 `/internal` 校验 |

> 说明：AC-21 要求「越权访问→拒绝并记录」。前端拦截已在 35 格全部生效；服务端对复核与审计两条链路已强制 403 并写审计。其余动作的服务端权限码在 T063 的契约与鉴权补强中落地，本矩阵不虚报为已完成。

## 4. 系统管理员与例外

- SYSTEM_ADMIN：全部动作放行，且是唯一能进入 /system/users 维护角色的角色之一（另一为 SAFETY_ADMIN）。
- 三员分立：SYSTEM_ADMIN / SAFETY_ADMIN / AUDITOR 互不兼任；覆盖导入与权限变更须双人复核，发起人与复核人不得同一人（INV-10）。
- 审计只读：任何角色对 `audit_log` 只能读，UPDATE/DELETE 由数据库触发器拒绝（INV-02）。

## 5. 执行方式

```bash
cd frontend && pnpm test -- guards
```

- `frontend/src/router/guards.test.ts` 逐格断言 35 格（22 放行 / 13 拒绝），另含未登录、token 过期、公开页、系统管理员、审计员只读 5 组用例。
- 后端证据：`mvn -pl system-service -am -Dtest=AuthPermissionTest,AuditAndExportTest test`。
