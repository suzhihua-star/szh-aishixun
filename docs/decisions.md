# 决策记录（ADR）

> 记录「当时为什么这么定」，而不是代码在做什么。每条含：背景、决策、后果、状态。
> 状态：`Accepted`（生效）、`Superseded`（被后续替代）、`Proposed`（待批）。
> 新增决策请追加编号，不改旧条目；推翻时把旧条目状态改为 `Superseded` 并注明被哪条替代。

## D-01 微服务拆分与每服务独占 schema

- **背景**：首版数据量约 1.3 万条，单体也能跑；但课程、系统、抽取、预测的变更节奏不同，且甲方要求「可独立部署的 AI 能力」。
- **决策**：5 个部署单元（gateway / system / data / ai / curriculum），4 个 schema；禁止跨 schema 物理外键与跨库 JOIN，跨服务只走 REST 与逻辑引用。
- **后果**：本地需 5 个进程与 4 个库；换来服务边界清晰、故障隔离。代价是联调与迁移变复杂（见 D-02）。
- **状态**：Accepted（plan.md §2）

## D-02 Java 8 与依赖基线固定在 Boot 2.7.18

- **背景**：校内环境以 Java 8 为主，甲方任务书亦写 Java 8；本机只有 JDK 21 编译器与 JRE 8 运行时。
- **决策**：`maven.compiler.release=8`，Boot 2.7.18 + Spring Cloud 2021.0.8 + SCA 2021.0.5.0；禁用 records/var/文本块/`List.of` 等 9+ 语法。构建用 JDK 21 编译、JRE 8 运行。
- **后果**：E2E 与单测里不能使用 `List.of`/`Path.of`；换 JDK 17 需要成体系升级（Superseded 时另立决策）。
- **状态**：Accepted（constitution.md）

## D-03 导入幂等以「来源 + 文件指纹」为键（INV-08）

- **背景**：同一份招聘数据重复上传会导致重复统计；早期靠人工核对。
- **决策**：`import_batch` 上建 `uk_batch_source_hash(source_id, file_hash)`；重复命中直接返回既有批次并附说明，不报错。前端指纹用 `client-文件名-行数`，因此 E2E 必须每次换文件名。
- **后果**：覆盖导入不再等同「重复导入」，必须走复核链路（D-06）；指纹不覆盖内容轻微变化的场景，那时按新批次处理。
- **状态**：Accepted（V2 迁移、T067/T068）

## D-04 登录用无状态 JWT，角色由网关透传

- **背景**：5 个服务若各自解析 token，密钥与规则容易漂移。
- **决策**：网关校验 HS256 并剥离客户端伪造的 `X-User-Id`/`X-User-Roles`，按 claims 重写后透传；服务端保留二次权限校验，不信任网关头。
- **后果**：密钥必须一致（`JWT_SECRET` 缺失会导致 401 且难排查，本轮踩过）；token 过期与权限变更的实时性依赖 5 分钟缓存（D-08 相关）。
- **状态**：Accepted（gateway JwtAuthFilter、system AuthorizationService）

## D-05 审计写入失败即阻断主操作（fail-closed）

- **背景**：审计是合规底线，丢一条日志比少做一次操作更严重。
- **决策**：审计用 REQUIRES_NEW 独立事务；写失败抛 `AUDIT_UNAVAILABLE`（503），主操作回滚；`audit_log` 由触发器禁止 UPDATE/DELETE。
- **后果**：审计库故障会让业务暂时不可用，这是有意为之；`docs/ops/audit-fail-closed.md` 给了处置步骤。
- **状态**：Accepted（T043/T044、T060）

## D-06 覆盖导入两段式：暂存 → 安全管理员复核 → 生效

- **背景**：覆盖会改历史数据，单人操作风险高（AC-25/INV-10）。
- **决策**：命中既有 dedupe_key 的批次不直接写入，先落 `import_overwrite_staging`（PENDING），批次置 REVIEWING；复核通过后由 data-service 应用并留版本，驳回则整批 REJECTED，原数据不动。
- **后果**：覆盖导入多一次人工；`review_request` 与暂存表需成对清理；自审被策略层拒绝（T071）。
- **状态**：Accepted（T071/T072）

## D-07 预测输出「数值 + 区间 + 方法 + 快照」，并支持复算

- **背景**：预测样本少（36 期封顶），单点数值容易被误读（INV-03/RSK-04）。
- **决策**：发布时固化输入序列物理副本与快照摘要，输出 OLS 点估计 + 残差 1.96σ 区间；样本 <30 拒绝发布；复算只读快照，结果落在区间内。
- **后果**：库体积随预测次数增长；区间在极小样本下会偏窄，文案必须标注「仅供参考」。
- **状态**：Accepted（T033/T034）

## D-08 开发期前端直连网关并启用 CORS

- **背景**：Node 24 下 Vite 代理转发网关时报 `Parse Error: Data after Connection: close`，改 keep-alive/close 均无效；服务端直连 200，说明问题在代理层。
- **决策**：开发期 `VITE_API_BASE_URL=http://127.0.0.1:18080/api/v1` 直连，网关加 `CorsWebFilter`（允许本机任意端口、暴露 `X-Trace-Id`）；Vite 代理保留但置 `Connection: close` 作为兜底。
- **后果**：生产需由 Nginx 同源或网关 CORS 收口；本地换端口无需改代码。代价是前端多一个跨域预检。
- **状态**：Accepted（4c073d3）

## D-09 抽取任务采用租约（lease）而非简单抢占

- **背景**：首版 `claimNext` 用 `UPDATE ... WHERE status='QUEUED'` 抢占，Worker 崩溃后任务永远 RUNNING；重启或双实例时无法回收。
- **决策**：`extract_task` 增 `lease_until`/`heartbeat_at`/`worker_id`（V7 迁移）；领取即写租约（默认 5 分钟），Worker 心跳续租；租约过期由回收接口重新置 QUEUED 并累加 `failed_count`。
- **后果**：多一个心跳调用；时钟偏差会导致误回收，约定以数据库时间为准（`NOW()`）。
- **状态**：Accepted（T079）

## D-10 提示词作为受版本管理的资产，调用可回放

- **背景**：AI 抽取结果要能回答「当时用的是哪版提示词、哪个模型」（AC-26）。
- **决策**：提示词只维护在 `docs/prompts/ai-business-prompts.md`（v1.0.0）；`extract_task` 记录 `prompt_version`/`input_hash`，`PromptRegistry` 按版本解析；回放接口只读保存的输入与输出，不重复调模型。
- **后果**：改提示词意味着新版本与新任务，历史任务保持可解释。
- **状态**：Accepted（T073/T074）

## D-11 服务发现用 Nacos，注册失败不阻断启动

- **背景**：plan D2/D9 要求微服务化与单机 Compose，网关需要按服务名路由；repo1/repo2 的 Nacos 版本与本机网络不可直接复用。
- **决策**：本机以 `nacos/nacos-server:v2.2.3` standalone 提供注册中心（`docker-compose.nacos.yml`），SCA 2021.0.5.0 + nacos-client 2.2.0 接入；group 固定 `NJUIT_INDUSTRY`；关闭 SCA 自动注册，由 `NacosSelfRegistrationConfiguration` 在启动后后台重试注册（30 次 × 2s）。
- **后果**：服务不会因 Nacos 抖动而启动失败；未注册成功的服务仍可直连端口工作；网关 `lb://` 路由依赖注册结果。
- **鉴权**：默认 `NACOS_AUTH_ENABLE=true`，token 与 identity 由环境变量覆盖；服务端只绑定 127.0.0.1，演示账号 nacos/nacos 仅用于本机。
- **状态**：Accepted（2026-12-07，已验证四服务注册、网关 lb 路由与登录）。

## D-12 AI 走 MiMo 实时接口，存量回填走 Batch

- **背景**：需求要求 AI 抽取、技能归一、报告生成与预测辅助；本地 8GB 显存跑不动 MiMo V2.6（未开源），API 直连最省事。
- **决策**：统一 OpenAI 兼容网关，`ai.gateway.provider=mimo` 时启用 `MimoAiGatewayAdapter`（`api-key` 头、`response_format=json_object`、429/5xx 重试一次、丢弃原文中不存在的 evidence）；存量 13,380 条岗位走 Batch API，语义等价 `/v1/chat/completions`，Batch 五折且在云端调度，本机只需提交与取回；回写结果一律 `review_status='PENDING'`、`field_risk='KEY'`，走人工复核后再进统计（INV-04）。
- **后果**：密钥只从环境变量读（不入库、不进日志）；Batch 失败不阻断实时路径；提示词版本与输入指纹随结果落库（AC-26）。
- **状态**：Accepted（2026-12-08，适配器单测 4/4、Batch 导出/提交/取回/回写脚本完成并做了本地 dry-run 与合成回写验证）。

## D-13 技能复核页「按需 AI 抽取」与网关失败语义

- **背景**：抽取 Worker 只有定时/接口触发，页面无法自证 AI 链路；旧实现网关不可用时返回 200 + QUEUED，前端只看到模糊结果，且队首失败会饿死后续任务。
- **决策**：新增 `POST /api/v1/extract/run?limit=1..50`，同步跑完本次任务并返回 taskId/processed/pending；网关不可用时同一任务连续失败 3 次置 `FAILED`，未满 3 次退回 `QUEUED` 并写 `error_message`；接口对 `QUEUED/RUNNING/FAILED` 一律 409 并回传原因；技能复核页提供 5/10/20 岗位入口与 toast 反馈。
- **后果**：未配置 `MIMO_API_KEY` 时点击会得到「未配置 ai.gateway.url」的明确提示而不是假成功；配置后一次点击产出 `KEY + PENDING` 候选，仍需人工复核进入统计（INV-04）。
- **状态**：Accepted（2026-12-08，ExtractWorkerTest 4/4、抽取三测试类全绿、页面回归通过）。

## D-14 AI 密钥只存本机 .env.ai.local

- **背景**：MiMo 密钥曾以明文出现在会话中；需求要求可运行，但仓库是公开 Gitee，密钥一旦提交即等于泄露。
- **决策**：`MIMO_API_KEY` 不写入任何受版本控制的文件、日志或接口响应；`scripts/start-demo.ps1` 启动时读取仓库根 `.env.ai.local`（已在 `.gitignore`），只补齐当前进程缺失的环境变量；该文件仅保留 `AI_PROVIDER/MIMO_MODEL/MIMO_API_KEY` 三行，权限归本机。
- **后果**：重新克隆仓库默认走 stub（不联网亦可演示）；配置密钥只需本地新建该文件，无需改代码；提交前用 `git diff --cached | Select-String 'sk-'` 兜底扫描。
- **状态**：Accepted（2026-12-10，真机抽取 3 个岗位产出 30 条候选、模型版本 `mimo-v2.6-flash`，仓库 grep 密钥 0 处）。

## D-15 抽取任务改为「入队 + 轮询」，请求不再等待模型跑完

- **背景**：20 个岗位一次抽取要一两分钟，`POST /extract/run` 同步等待会撞上浏览器/网关超时，用户只看到「请求未能完成」；同时进度按候选计数，出现 67/20 的越界显示。
- **决策**：`POST /api/v1/extract/run` 只做入队并立即返回 `taskId`（QUEUED），由 ai-service 单线程后台执行器顺序消费；新增 `GET /api/v1/extract/tasks/{id}` 返回 `status/requested/processed/failed/pending`；`processed` 改为按岗位累加（`ExtractTaskService.advance`），候选条数不再参与进度；页面轮询并在按钮上显示「已处理 x/y」，失败时展示 `error_message`。
- **后果**：5 个岗位实测提交 81ms、后台 5/5 完成；20 个岗位也不再超时。`ExtractRunService.run()` 保留同步等待语义供脚本/测试使用，页面走 `submit()`。
- **状态**：Accepted（2026-12-10，`POST /extract/run?limit=5` 返回 taskId=11 QUEUED，轮询至 SUCCEEDED processed=5/5，pending=472；前端 typecheck 0、vitest 37 绿）。

## D-16 热度分析快照：窗口留空回退数据范围，区域按全称容错，岗位级技能按全部招聘需求归集

- **背景**：用户点「生成快照」只看到「没有关联批次 / 没有可展示数值」。现场排查出三层原因：① 页面上次填的 2026 年窗口与数据（2024-03-28～09-29）不重叠；② 区域输入「江苏」而库内存「江苏省」，城市同理；③ AI 按岗位抽取的技能 posting_id 为空，原视图按 posting 关联岗位，复核通过后仍进不了统计。
- **决策**：`POST /stats/snapshots` 窗口留空时取该区域实际发布日期范围（findDateRange）；区域匹配同时接受全称与简称（CONCAT 省/市/自治区/市）；`v_eligible_job_skill` 改为岗位级视图，聚合 SQL 用 `jp.job_id = js.job_id` 把岗位级技能归集到该岗位的全部招聘需求（`COUNT(DISTINCT js.job_id)` 去重）；窗口与数据有交集但无已复核技能 → 409 并给出数据集范围与复核引导；窗口完全在数据范围外 → 合法空快照（页面显示 0，不报错）。
- **后果**：江苏省/南京市默认窗口生成快照成功（2024-05-18～09-26，1 条已复核技能）；2023 年窗口返回空快照而不是报错；data-service 13 个测试类全绿。
- **状态**：Accepted（2026-12-10，STAT202612101428310001 与 STAT202612101440170001；前端 typecheck 0、vitest 37 待复跑）。


## D-18 复核通过即登记技能，统计快照不可变

- 背景：AI 抽取出的候选技能里，新词（字典里没有）`skill_id` 为空；旧版 approve 只更新既有 `job_skill`，导致「全部通过」后统计依旧没有数据。
- 决策：
  1. approve 时若无 `skill_id`，按候选文本查字典，命中复用；未命中则插入 `data_db.skill`（`SK-AI*` 编码、`AI_EXTRACT` 分类、来源取 ZL2024），再写 `job_skill`（`extract_source='AI'`、记录复核人与模型版本）。
  2. `job_skill` 唯一键对 `posting_id=NULL` 不生效（MySQL NULL 互不相等），写库前按 `(job_id, skill_id, posting_id)` 显式查重，存在则更新、不存在再插入。
  3. 统计快照按 `(metricCode, 区域, 窗口)` 去重：同样参数再 POST 返回既有快照，不随审批数据自动刷新。口径更新由 D-19 的 CALIBER 版本机制处理：新建快照并把旧 READY 快照置为 SUPERSEDED，原「删除旧快照重建」做法已废止。
  4. 区域参数：`city` 允许为空表示全省；城市匹配对「南京 / 南京市」做 CONCAT 容错。`city=null` 仍按非法参数拒绝（1001）。
- 影响：演示库现存 1315 条 APPROVED（另 2 条 REJECTED）、583 个技能、695 条可统计技能要求；江苏省/南京重建后快照 23 个技能，全省快照 77 个，看板与热度分析恢复可用。
- 回滚：删除 `SK-AI%` 技能与对应 `job_skill` 行，再按批次重建统计；快照按 `metric_code + scope` 单条删除。

## D-19 技能趋势按发布月份展开，新增招聘需求趋势口径

- **背景**：技能趋势图长期只有一期。排查发现三层原因：① 后端只接受 `SKILL_HEAT`，切到 `SKILL_TREND` 返回 400，前端保留旧快照；② `stat_result.period` 固定写窗口末日，23 个技能全落在同一天；③ 南京可统计技能行只有 23 条、全在 2024-07，即使按期展开也只有一期。
- **决策**：
  1. 技能热度/趋势按 `job_posting.publish_date` 所在月聚合，`period` 取当月 1 日；同一技能跨月写多条，排名按「同一周期内」计算。
  2. 口径版本写进 `caliber_note` 前缀（技能 `CALIBER-2`），同指标的 READY 查询包含口径；新快照就绪后把同指标/窗口/范围的旧 READY 快照置为 `SUPERSEDED`，保留可追溯历史（INV-06）。V12 已将旧快照置为 SUPERSEDED。
  3. 新增 `POSTING_TREND`：统计窗口内 `ACTIVE` 岗位/企业下的 `ACTIVE` 招聘需求条数，按发布月份聚合，不要求岗位技能已复核；实体类型 `REGION`、`entity_id=0`，口径 `CALIBER-1`。与技能口径分开成快照，不得混算。V13 扩展 `metric_code` 与 `entity_type` 枚举。
  4. 前端只展示到月；单期数据不画线，改为「样本不足」提示，避免一个点被误读成趋势。
- **后果**：南京 `POSTING_TREND` 快照 #29 返回 2024-05～09 共 5 期（29/91/89/115/21 条），确认月度口径生效；技能趋势仍受已复核数据覆盖限制，需继续补复核。后端 56 例、前端 39 例与 `typecheck` 全绿。
- **状态**：Accepted（2026-12-10，data-service v13；`POST /stats/snapshots` 的 `POSTING_TREND` 返回 5 期，重复请求命中同一快照 #29）。
