# API 契约（docs/api-contract.md）

> 从 `plan.md` v0.2 §3 拆出：路由、错误码与核心 DTO。服务归属见 `plan.md` §2，此处不重复。**性质是骨架，不是冻结契约**——字段在 `tasks` 阶段按切片细化，实现时以代码与 `docs/api/contract.json` 为准。
> 统一前缀 `/api/v1`；响应体 `{ code, message, data, traceId }`；分页 `{ page, size, total, items }`。

## 1. 页面路由

| 路由 | 页面 | 关键能力 | 主要 Store |
|---|---|---|---|
| `/login` | 登录 | 账号密码、错误提示 | `auth` |
| `/dashboard` | 总览 | 数据量、近 12 月趋势、待办（复核/评审/预警） | `dashboard` |
| `/sources` | 数据来源 | 登记、授权、状态、合规说明 | `source` |
| `/imports`、`/imports/:id` | 导入批次 | 上传/提交、校验结果、错误明细、确认入库 | `import` |
| `/masterdata/enterprises`、`/jobs`、`/postings` | 主数据 | 多维筛选、详情、版本链 | `masterdata` |
| `/skills`、`/skills/review` | 技能与复核 | 标签维护、同义合并、抽取结果复核 | `skill`、`review` |
| `/analysis/heat`、`/trend`、`/associations` | 分析 | 热力图、趋势线、关联网络、口径说明 | `analysis` |
| `/forecast/models`、`/results`、`/alerts` | 预测 | 发起、发布、复算、排行、预警 | `forecast` |
| `/curriculum/courses`、`/coverage`、`/cases` | 课程与资源 | 覆盖与缺口、案例检索与上传 | `curriculum` |
| `/proposals`、`/proposals/:id` | 调整建议 | 新建、依据链、提交、评审、归档 | `proposal` |
| `/system/users`、`/roles`、`/audit/logs`、`/audit/exports`、`/system/reviews` | 系统与审计 | 用户角色、权限、日志、复核单、报表导出 | `system`、`audit` |

## 2. RESTful 路由骨架

| 接口路径 | Method | 功能 | 核心 Request | 核心 Response | 异常状态码 |
|---|---|---|---|---|---|
| `/auth/login` | POST | 登录 | `{username,password}` | `{token,expiresIn,user}` | 400/401/403 |
| `/auth/logout` | POST | 登出并记日志 | — | 204 | 401/503 |
| `/auth/me` | GET | 当前用户与权限 | — | `{user,permissions[]}` | 401 |
| `/sources` | GET | 来源列表 | `status,type,page` | `Page<SourceView>` | 401/403 |
| `/sources` | POST | 登记来源 | `{name,type,channel,licenseNote}` | `SourceView` | 403/409/422 |
| `/sources/{id}` | PUT | 更新来源 | `{name,licenseNote,status}` | `SourceView` | 403/404/409 |
| `/sources/{id}/authorize` | POST | 授权登记生效；仅 `SYSTEM_ADMIN`，`X-User-Id` 记为授权人 | `{docRef,validUntil}` | `SourceView` | 403/404/409 |
| `/imports` | POST | 创建并提交批次 | `{sourceId,mode,payload/fileRef}` | `{batchId,batchNo,status}` | 403/409/413/422 |
| `/imports` | GET | 批次列表 | `sourceId,status,dateRange` | `Page<BatchView>` | 401/403 |
| `/imports/{id}` | GET | 批次详情 | — | `BatchDetail`（统计+错误摘要） | 404 |
| `/imports/{id}/errors` | GET | 错误明细 | `page` | `Page<ImportErrorView>` | 404 |
| `/imports/{id}/validate` | POST | 重新校验 | — | `BatchView` | 404/409/422 |
| `/imports/{id}/confirm` | POST | 确认入库 | — | `BatchView(已入库)` | 404/409/422/503 |
| `/imports/{id}/overwrite` | POST | 覆盖导入（须已批准复核单） | `{reviewNo}` | `BatchView` | 403/409/422 |
| `/imports/{id}/review` | POST | 复核裁决回调（system → data，仅内部） | `{approved,reviewerId,reviewId,reason}` | `BatchView` | 404/409/422 |
| `/reviews` | POST | 发起复核（覆盖导入/权限变更） | `{reviewType,objectType,objectId,reason}` | `{reviewNo,status}` | 403/422 |
| `/reviews` | GET | 待复核队列 | `status,reviewType,page` | `Page<ReviewView>` | 403 |
| `/reviews/{id}/decide` | POST | 复核决定 | `{approve:boolean,reason}` | `ReviewView` | 403/404/409/422 |
| `/enterprises` | GET | 企业查询 | `region,keyword,page` | `Page<EnterpriseView>` | 401 |
| `/jobs` | GET | 岗位查询 | `region,skillId,keyword` | `Page<JobView>` | 401 |
| `/jobs/{id}` | GET | 岗位详情 | — | `JobDetail`（技能、来源、版本） | 404 |
| `/postings` | GET | 招聘需求查询 | `jobId,region,dateRange` | `Page<PostingView>` | 401 |
| `/skills` | GET | 技能查询 | `type,status,keyword` | `Page<SkillView>` | 401 |
| `/skills/{id}` | PUT | 修正技能 | `{name,type,note}` | `SkillView` | 403/409/422 |
| `/skills/{id}/merge` | POST | 同义合并 | `{targetSkillId,aliasName}` | `{affectedRows}` | 403/409/422 |
| `/records/{entityType}/{id}/versions` | GET | 版本链 | `page` | `Page<VersionView>` | 404 |
| `/extract/run` | POST | 页面一键抽取：入队后后台执行，立即返回 `taskId` | `limit` | `{taskId,requested,status,modelVersion}` | 409/422/503 |
| `/extract/tasks` | POST | 发起抽取 | `{scope,modelVersion,limit}` | `TaskView` | 403/422/503 |
| `/extract/tasks/{id}` | GET | 任务进度 | — | `TaskView` | 404 |
| `/extract/results` | GET | 复核队列 | `status,risk,keyword` | `Page<ResultView>` | 403 |
| `/extract/results/{id}/review` | POST | 复核决定 | `{decision,note,skillId?}` | `ResultView` | 403/404/409/422 |
| `/stats/heat` | POST | 生成热度快照 | `{region,window,entityType,metric}` | `{snapshotId,items[]}` | 422/503 |
| `/stats/{snapshotId}` | GET | 快照结果 | — | `StatView` | 404 |
| `/stats/trend` | POST | 趋势序列 | `{region,range,entityType}` | `SeriesView` | 422 |
| `/stats/associations` | GET | 技能关联 | `skillId,region,window` | `AssociationView[]` | 422 |
| `/forecasts` | GET | 预测快照列表；管理面板可按维度/状态/关键词筛选（默认含 DELETED，下拉只列有效快照） | `entityType,status,keyword,limit` | `ForecastSnapshotSummary[]`（label/alertCount/evaluationMape/deletedAt） | 401/422 |
| `/forecasts/models` | GET | 可选预测模型与样本门槛（LINEAR / HOLT / AUTO / MIMO） | — | `ForecastModelView[]` | 401 |
| `/forecasts/publish` | POST | 单对象发起预测 | `{entityType,entityId,regionCode,horizonYears,modelCode,modelVersion,dataCutoff,operatorId}`（1–2 年） | `ForecastView` | 403/422/503 |
| `/forecasts/batch` | POST | 按区域/岗位/技能 TopN 批量发起，返回排行、评估与预警 | `{entityType,regionCode,horizonYears,modelCode,modelVersion,topN,alertThreshold,dataCutoff,operatorId}`（可带 `province/city`） | `ForecastView`（含 ranking/evaluation/advice） | 403/422/503 |
| `/forecasts/candidates` | GET | 可预测对象候选（按总热度排序） | `entityType,limit,province,city` | `ForecastCandidateView[]` | 401/422 |
| `/forecasts/{snapshotId}` | GET | 预测详情 | — | `ForecastView`（results / ranking / evaluation / history / advice） | 404 |
| `/forecasts/{snapshotId}/series` | GET | 单实体历史 + 预测序列 | `entityType,entityId,regionCode` | `ForecastSeriesPoint[]` | 404/422 |
| `/forecasts/{snapshotId}/recalc` | POST | 复算核对 | — | `ForecastView`（含逐条复算差值） | 404/409 |
| `/forecasts/{snapshotId}/label` | PUT | 修改快照备注名（≤120 字，空串清除） | `operatorId` + `{label}` | `ForecastSnapshotSummary` | 400/404/409 |
| `/forecasts/{snapshotId}` | DELETE | 逻辑删除快照：结果置 INVALID、未关预警置 CLOSED，不物理删除 | `operatorId` | `ForecastSnapshotSummary`（status=DELETED） | 404/409 |
| `/alerts` | GET | 预警清单 | `status,type,page` | `Page<AlertView>` | 401 |
| `/alerts/{id}/close` | POST | 关闭预警 | `{reason}` | `AlertView` | 403/404/409 |
| `/courses` | GET/POST | 课程查询/新增 | `{courseCode,courseName,credit,hours,description,kpIds[]}` | `CourseView` | 403/409/422 |
| `/knowledge-points` | GET/POST | 知识点目录查询/新增；新增仅系统管理员、专业负责人、教师 | `keyword`；`{kpCode,kpName,kpType,stage,difficulty,description,skillIds[]}` | `KpView[]` / `KpView` | 400/401/403/409 |
| `/courses/{id}/coverage` | GET | 覆盖与缺口 | — | `CoverageView` | 404 |
| `/courses/{id}/kps` | POST | 已有课程补充知识点 | `{kpIds[]}` | `CoverageView` | 403/404/422 |
| `/mappings/skill-kp` | POST/DELETE | 技能—知识点映射 | `{skillId,kpId,weight}` | `MappingView` / 204 | 403/409 |
| `/cases` | GET/POST | 案例检索/上传 | `multipart(title,kpIds,file)` | `CaseView` | 403/413/422 |
| `/cases/{id}/versions` | GET | 资源版本 | — | `Page<CaseVersionView>` | 404 |
| `/proposals` | GET/POST | 建议列表/新建 | `{academicYear,type,title,evidence[]}` | `ProposalView` | 403/422 |
| `/proposals/{id}` | GET/PUT | 详情/编辑 | — | `ProposalDetail` | 403/404/409 |
| `/proposals/{id}/submit` | POST | 提交评审 | — | `ProposalView` | 403/409/422 |
| `/proposals/{id}/review` | POST | 评审决定 | `{decision,comment}` | `ProposalView` | 403/409/422 |
| `/proposals/{id}/evidence` | GET | 依据链 | — | `EvidenceView[]` | 404 |
| `/proposals/{id}/projects` | GET | 配套项目清单 | — | `ProjectItemView[]` | 404 |
| `/proposals/{proposalId}/projects/{projectId}` | PUT | 维护配套项目负责人/截止/状态 | `{itemName,description,deliverable,ownerId,dueDate,status}` | — | 404/422 |
| `/projects` | GET | 配套项目清单（兼容旧路径） | `year` | `ProjectItemView[]` | 401 |
| `/users` | GET/POST | 用户管理：列表 / 新增账号（仅 `SYSTEM_ADMIN`，AC-28） | `{username,displayName,password,roleCodes[]}`；需 `X-User-Id`/`X-User-Name`/`X-User-Roles` | `UserView` | 400/403/409 |
| `/users/{id}` | DELETE | 停用账号（逻辑删除、收回角色、保留审计；禁止停用自己或最后一个系统管理员） | — | `UserView`（status=DISABLED） | 400/403/404/409 |
| `/users/{id}/roles` | PUT | 调整角色 | `{roleCodes[]}` | `UserView` | 403/409/422 |
| `/audit/logs` | GET | 审计日志（只读） | `user,eventType,dateRange` | `Page<AuditView>` | 403 |
| `/audit/exports` | POST | 导出审计报表 | `{dateRange,format}` | `{exportId,status}` | 403/422 |
| `/audit/exports/{id}` | GET | 下载报表 | — | 文件流 | 403/404 |
| `/dashboard/overview` | GET | 总览指标 | — | `OverviewView` | 401 |

## 3. 错误码

| HTTP | 业务码 | 语义 | 前端表现 |
|---|---|---|---|
| 400 | `INVALID_ARGUMENT` | 参数格式错误 | 字段级提示 |
| 401 | `UNAUTHENTICATED` | 未登录/令牌失效 | 跳登录并回跳 |
| 403 | `FORBIDDEN` / `ROLE_DENIED` / `REVIEW_SELF_DENIED` | 越权、发起人自审（AC-21/25） | 页面级无权限提示 + Toast |
| 404 | `NOT_FOUND` | 资源不存在 | 空态页 |
| 409 | `STATE_CONFLICT` / `DUPLICATE` | 状态机不允许、唯一键冲突 | 提示当前状态并刷新 |
| 422 | `SOURCE_NOT_AUTHORIZED`、`KEY_FIELD_UNREVIEWED`、`INSUFFICIENT_SAMPLE`、`EVIDENCE_INSUFFICIENT`、`REVIEW_REQUIRED` | 业务规则不满足（AC-02/08/14/18/25） | 就地说明原因与处理入口 |
| 500 | `INTERNAL_ERROR` | 未预期故障 | 通用错误页 + traceId |
| 503 | `AUDIT_UNAVAILABLE` / `AI_UNAVAILABLE` / `STORAGE_UNAVAILABLE` | 审计写失败、外部能力不可用 | 阻断式提示，禁止「假装成功」 |

## 4. 核心 DTO（示意）

| DTO | 关键字段 |
|---|---|
| `LoginResponse` | token、expiresIn、user{id,name,roles} |
| `BatchView` | id、batchNo、sourceName、status、total/valid/invalid、createdAt |
| `JobDetail` | job、postings[]、skills[]{skillId,name,level,reviewStatus,eligible}、source、versions |
| `ReviewCommand` | resultId、decision(APPROVE/REJECT)、note、correctedSkillId |
| `HeatQuery` | region、from、to、entityType(JOB/SKILL)、metric |
| `ForecastView` | snapshotId、modelVersion、horizon（1–2）、rows[]{entity,year,value,lower,upper,methodNote}、status |
| `ProposalDetail` | proposal、evidence[]{type,refId,summary}、reviews[]、status |
| `ReviewView` | id、reviewNo、reviewType、objectType、objectId、requester、reviewer、status、reason、createdAt、reviewedAt |
| `AuditQuery` | user、eventType、from、to、page |
| `ApiError` | code、message、details[]、traceId |
