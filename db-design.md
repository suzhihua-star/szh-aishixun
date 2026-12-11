# 产业数据库与人才需求预测系统 数据库设计

## 1. 文档元信息

| 字段 | 内容 |
|---|---|
| 状态 | 草案（v0.6 修订，待评审） |
| 作者 | 待确认 |
| 日期 | 2026-11-27 |
| 关联需求文档版本 | `spec.md` v0.3（草案，待复核） |
| 关联配置文档 | `AGENTS.md`（技术栈与工程约定） |
| 数据库 | MySQL 8.0（关系型，InnoDB），按服务拆 4 个 schema |
| 版本 | v0.6（extract_result 增加提示词版本与输入指纹，支撑 AC-26 重放；其余沿用 v0.5） |

## 2. 设计背景与目标

系统需把长三角软件服务业的合规来源数据纳入统一底座，支撑岗位技能分析、年度预测、课程映射与专业调整建议，并满足审计对来源、版本与结论依据的追溯要求（spec.md §2）。

设计目标：

- **引用完整性**：同一 schema（即同一服务边界）内，业务关系用外键约束保证，不靠应用层自觉；跨 schema 只做逻辑引用。
- **版本可追溯**：覆盖、合并、删除均保留历史快照，当前版本与历史版本可同时查询（INV-06、AC-06）。
- **写热点隔离**：采集导入、AI 抽取、统计、预测四类写入分属不同表域，避免长事务互相阻塞。
- **审计不可篡改**：审计日志 append-only，应用账号无 UPDATE/DELETE 权限，并以触发器兜底（INV-02）。
- **口径可复算**：统计与预测都绑定输入快照与模型版本，结果可重跑（INV-03、AC-12、AC-16）。
- **个人信息最小化**：只保存岗位层面数据，不建个人简历、联系方式类表。

## 3. 术语表（Glossary）

| 术语 | 定义 | 来源 |
|---|---|---|
| 记录版本 | 某条业务记录在某次变更后的完整快照，含版本号与变更字段 | 本设计新增 |
| 当前版本 | 业务表中正在生效的那一行数据；历史版本存放在 `record_version` | 本设计新增 |
| 批次 | 一次导入行为的完整记录，含来源、行数统计与最终状态 | REQ-01 |
| 授权登记 | 数据来源完成合法性确认并登记的状态；未登记不得导入 | INV-07 |
| 关键字段 | 直接影响统计口径或决策结论、必须人工复核的字段 | spec.md 术语表、TBD-05 |
| 低风险字段 | 达到置信度阈值即可自动生效的字段 | spec.md 术语表、TBD-05 |
| 抽取候选 | AI 从岗位文本中识别出、尚未转为正式技能要求的技能/工具/能力 | REQ-04 |
| 技能要求 | 经复核后生效的「岗位—技能」关系及其要求等级 | REQ-04、REQ-05 |
| 统计快照 | 某次热度/趋势计算所用口径、窗口与参与批次的固化记录 | REQ-06、AC-12 |
| 预测输入快照 | 预测计算实际使用的数据副本（物理快照），用于复算 | INV-03、AC-16 |
| 预测区间 | 预测值可能落入的上下界 | spec.md 术语表 |
| 依据链 | 建议 → 统计/预测结果 → 数据批次的完整引用链 | INV-05、AC-18 |
| 逻辑失效 | 用状态位标记不可用，但不物理删除记录 | INV-06 |

## 4. 数据库选型说明

- **类型**：关系型。业务实体之间是强关系（企业—岗位—招聘需求—技能—课程），需要事务与外键约束。
- **引擎 / 方言**：MySQL 8.0，InnoDB，字符集 `utf8mb4`，排序规则 `utf8mb4_0900_ai_ci`。
- **来源**：甲方任务书表 7-4 明确「MySQL 8.0 + Redis」。本文只说明采用前提与适配约束，不臆造选型理由。
- **适配约束**：
  - Redis 仅作缓存与会话，不承载主数据；缓存失效不影响数据正确性。
  - 全文检索与向量库「按场景接入」——首版是否启用待确认（TBD-04）；本文不为其建模。
  - MySQL 8.0 原生 JSON 用于变更快照与任务参数；JSON 字段不承担主查询条件。
  - 审计日志按年分表（`audit_log_YYYY`），应用层视图统一读取。

### 4.1 服务与 schema 归属

微服务边界即 schema 边界：每个服务独占一个 schema、独立 Flyway 迁移、独立数据库账号；跨 schema 只做逻辑引用（不建外键、不跨库 JOIN、不共享 DAO）。

| schema | 服务 | 表（db-design 编号） | 迁移批次 |
|---|---|---|---|
| system_db | system-service | 31 `sys_user`、32 `sys_role`、33 `sys_permission`、34 `sys_user_role`、35 `sys_role_permission`、36 `audit_log`、37 `review_request` | V5、V6 |
| data_db | data-service | 01 `data_source`、02 `import_batch`、03 `enterprise`、04 `job`、05 `job_posting`、06 `skill`、07 `skill_alias`、08 `job_skill`、09 `record_version`、10 `quality_issue`、13 `stat_snapshot`、14 `stat_result`、27 `adjustment_proposal`、28 `proposal_evidence`、29 `proposal_review`、30 `project_item`、38 `region_dict`、39 `import_overwrite_staging` | V2、V3、V5 |
| ai_db | ai-service | 11 `extract_task`、12 `extract_result`、15 `forecast_model`、16 `forecast_snapshot`、17 `forecast_input_series`、18 `forecast_result`、19 `alert`、20 `forecast_eval` | V4 |
| curriculum_db | curriculum-service | 21 `course`、22 `knowledge_point`、23 `course_kp`、24 `skill_kp`、25 `case_resource`、26 `case_resource_kp` | V3 |

**统计口径视图**：`data_db.v_eligible_job_skill`（V6 迁移）统一过滤「技能要求可统计 + 需求 ACTIVE + 岗位 ACTIVE + 企业 ACTIVE」，统计与预测输入都从这里取数（INV-09、AC-24）。

**跨 schema 引用清单（逻辑引用，不建外键）**

| 引用方（schema.表.字段） | 被引用方 | 替代机制 |
|---|---|---|
| ai_db.extract_task.job_id | data_db.job.id | 调用方 data-service 校验后下单；ai-service 只读副本，定时对账孤儿任务 |
| ai_db.extract_result.job_id | data_db.job.id | 同上；结果只存 job_id 与文本哈希，不复制岗位主数据 |
| ai_db.forecast_input_series.job_id / skill_id | data_db.job / skill | 快照生成时校验存在性，快照内保存物理副本 |
| ai_db.forecast_result.entity_id | 多态（job/skill/region） | 与 `entity_type` 联合校验；发布前由 ai-service 校验 |
| data_db.proposal_evidence.evidence_id | 多态（stat/forecast/version） | 应用层写证据链前校验；孤儿依据由巡检任务告警 |
| curriculum_db.skill_kp.skill_id | data_db.skill.id | 映射保存前调用 data-service 校验；失效标签标记不删除 |
| curriculum_db.case_resource_kp.kp_id → 同 schema | — | 正常外键 |
| system_db.audit_log 业务对象 | 各 schema | 只记 `object_type + object_id`，不建引用，避免跨库强耦合 |

> 现有 13 个外键（CONSTRAINT-02..13）全部落在同一 schema 内，无需改造；跨 schema 一致性由服务接口校验 + 定时对账保证，不引入分布式事务。

## 5. 概念数据模型 (CDM)

### 5.1 实体关系图

```mermaid
erDiagram
    DATA_SOURCE ||--o{ IMPORT_BATCH : "REL-06"
    IMPORT_BATCH ||--o{ RECORD_VERSION : "REL-07"
    IMPORT_BATCH ||--o{ QUALITY_ISSUE : "REL-09"
    IMPORT_BATCH ||--o| REVIEW_REQUEST : "REL-30"
    ENTERPRISE ||--o{ JOB : "REL-01"
    JOB ||--o{ JOB_POSTING : "REL-02"
    JOB ||--o{ JOB_SKILL : "REL-03"
    SKILL ||--o{ JOB_SKILL : "REL-04"
    SKILL ||--o{ SKILL_ALIAS : "REL-05"
    SKILL ||--o{ SKILL : "REL-29"
    EXTRACT_TASK ||--o{ EXTRACT_RESULT : "REL-10"
    SKILL ||--o{ EXTRACT_RESULT : "REL-11"
    STAT_SNAPSHOT ||--o{ STAT_RESULT : "REL-12"
    FORECAST_MODEL ||--o{ FORECAST_SNAPSHOT : "REL-13"
    FORECAST_SNAPSHOT ||--o{ FORECAST_INPUT_SERIES : "REL-14"
    FORECAST_SNAPSHOT ||--o{ FORECAST_RESULT : "REL-15"
    FORECAST_MODEL ||--o{ FORECAST_EVAL : "REL-16"
    FORECAST_RESULT ||--o{ ALERT : "REL-17"
```

```mermaid
erDiagram
    COURSE ||--o{ COURSE_KP : "REL-18"
    KNOWLEDGE_POINT ||--o{ COURSE_KP : "REL-19"
    KNOWLEDGE_POINT ||--o{ SKILL_KP : "REL-20"
    SKILL ||--o{ SKILL_KP : "REL-21"
    CASE_RESOURCE ||--o{ CASE_RESOURCE_KP : "REL-22"
    ADJUSTMENT_PROPOSAL ||--o{ PROPOSAL_EVIDENCE : "REL-23"
    ADJUSTMENT_PROPOSAL ||--o{ PROPOSAL_REVIEW : "REL-24"
    ADJUSTMENT_PROPOSAL ||--o{ PROJECT_ITEM : "REL-25"
    SYS_USER ||--o{ SYS_USER_ROLE : "REL-26"
    SYS_ROLE ||--o{ SYS_USER_ROLE : "REL-26"
    SYS_ROLE ||--o{ SYS_ROLE_PERMISSION : "REL-27"
    SYS_PERMISSION ||--o{ SYS_ROLE_PERMISSION : "REL-27"
    SYS_USER ||--o{ AUDIT_LOG : "REL-28"
    SYS_USER ||--o{ REVIEW_REQUEST : "REL-31"
```

### 5.2 核心实体清单

| 编号 | 实体名 | 职责（一句话） | 来源 |
|---|---|---|---|
| ENTITY-01 | 数据来源 | 登记数据来源与授权状态、合规说明 | REQ-01、INV-07 |
| ENTITY-02 | 导入批次 | 一次导入的完整记录与结果统计 | REQ-01、REQ-03 |
| ENTITY-03 | 企业 | 软件与信息技术服务业用人单位 | REQ-01、D1 |
| ENTITY-04 | 岗位 | 归一化的岗位定义与职责、要求文本 | REQ-01、REQ-04 |
| ENTITY-05 | 招聘需求 | 某来源下某岗位的一次招聘发布 | REQ-01、指标 2 |
| ENTITY-06 | 技能 | 统一命名的技能/工具/工程能力词条 | REQ-05、D2 |
| ENTITY-07 | 技能同义映射 | 别名、缩写、中英文与错拼归一 | REQ-05、AC-11 |
| ENTITY-08 | 岗位—技能要求 | 复核后生效的岗位技能要求及等级 | REQ-04、INV-04 |
| ENTITY-09 | 记录版本 | 任意业务记录的版本快照与变更轨迹 | INV-06、AC-06 |
| ENTITY-10 | 数据质量问题 | 缺失、重复、异常、冲突的检测与处理台账 | REQ-02、指标 2 |
| ENTITY-11 | AI 抽取任务 | 异步抽取/分析/预测任务的调度状态 | REQ-04、任务书异步 |
| ENTITY-12 | 抽取结果 | AI 识别出的技能候选及置信度、复核状态 | REQ-04、AC-07～09 |
| ENTITY-13 | 统计快照 | 热度/趋势/关联计算的口径与批次固化 | REQ-06、AC-12 |
| ENTITY-14 | 统计结果 | 口径下的岗位/技能指标数值与排名 | REQ-06 |
| ENTITY-15 | 预测模型版本 | 模型标识、版本、参数与评估指标 | REQ-07、REQ-09 |
| ENTITY-16 | 预测输入快照 | 预测实际输入的物理数据副本 | INV-03 |
| ENTITY-17 | 预测输入序列 | 快照内的指标时间序列明细 | INV-03、AC-16 |
| ENTITY-18 | 预测结果 | 逐岗位/技能/区域/年度的数值与区间 | REQ-07、AC-13 |
| ENTITY-19 | 预警 | 热度或需求异常变化的判定记录 | REQ-08、AC-15 |
| ENTITY-20 | 模型评估 | 回溯评估与复算差异记录 | REQ-09、AC-16 |
| ENTITY-21 | 课程 | 专业课程及其学分学时 | REQ-10、D4 |
| ENTITY-22 | 知识技能点 | 课程可覆盖的最小知识/技能单元 | REQ-10、D4 |
| ENTITY-23 | 课程—知识点 | 课程对知识点的覆盖关系与覆盖程度 | REQ-10、AC-17 |
| ENTITY-24 | 技能—知识点 | 技能与知识点的对应关系 | REQ-10 |
| ENTITY-25 | 案例资源 | 软件工程全环节案例与项目资源 | REQ-12、AC-19 |
| ENTITY-26 | 案例资源—知识点 | 资源与知识点的关联 | REQ-12、AC-19 |
| ENTITY-27 | 专业调整建议 | 年度调整建议及配套项目清单 | REQ-11、AC-18 |
| ENTITY-28 | 建议依据 | 建议引用的数据、统计与预测结果 | INV-05、AC-18 |
| ENTITY-29 | 建议评审 | 建议的评审记录与结论 | REQ-11、TBD-02 |
| ENTITY-30 | 配套项目清单 | 建议配套的项目与交付物 | REQ-11 |
| ENTITY-31 | 用户 | 系统账号与归属 | REQ-14 |
| ENTITY-32 | 角色 | 五类业务角色与三员分立角色 | REQ-14、任务书表 7-7 |
| ENTITY-33 | 权限 | 功能点级操作权限 | REQ-14、AC-21 |
| ENTITY-34 | 用户角色 | 用户与角色的授予关系 | REQ-14 |
| ENTITY-35 | 角色权限 | 角色与权限的授予关系 | REQ-14 |
| ENTITY-36 | 审计日志 | 登录与关键操作的全量只读记录 | REQ-13、REQ-15、INV-02 |
| ENTITY-37 | 复核单 | 覆盖导入与高危操作的发起、复核与结论 | INV-10、AC-25 |
| ENTITY-38 | 区域字典 | 城市到省/直辖市的映射，用于区域维度归一 | 指标 2、AC-12 |
| ENTITY-39 | 覆盖导入暂存 | 复核前保存待生效的覆盖值，裁决后应用或拒绝 | INV-10、AC-25 |

### 5.3 实体关系清单

| 编号 | 关系 | 基数 | 可空性 | 级联策略 | 来源 |
|---|---|---|---|---|---|
| REL-01 | 企业 → 岗位 | 1:N | 岗位企业不可空 | 限制删除 | REQ-01 |
| REL-02 | 岗位 → 招聘需求 | 1:N | 需求岗位不可空 | 限制删除 | REQ-01 |
| REL-03 | 岗位 → 岗位—技能要求 | 1:N | 不可空 | 级联删除（仅草稿态） | REQ-04 |
| REL-04 | 技能 → 岗位—技能要求 | 1:N | 不可空 | 限制删除 | REQ-05 |
| REL-05 | 技能 → 技能同义映射 | 1:N | 不可空 | 级联删除 | REQ-05 |
| REL-06 | 数据来源 → 导入批次 | 1:N | 不可空 | 限制删除 | REQ-01 |
| REL-07 | 导入批次 → 记录版本 | 1:N | 可空（非导入产生的变更） | 无操作 | REQ-03 |
| REL-08 | 记录版本 → 任意实体 | N:1（多态） | — | 无外键，见 §7 | INV-06 |
| REL-09 | 导入批次 → 数据质量问题 | 1:N | 可空 | 无操作 | REQ-02 |
| REL-10 | 抽取任务 → 抽取结果 | 1:N | 不可空 | 级联删除（任务失败清理） | REQ-04 |
| REL-11 | 技能 → 抽取结果 | 1:N | 可空（未归并候选） | 限制删除 | REQ-05 |
| REL-12 | 统计快照 → 统计结果 | 1:N | 不可空 | 级联删除 | REQ-06 |
| REL-13 | 预测模型 → 预测输入快照 | 1:N | 不可空 | 限制删除 | REQ-07 |
| REL-14 | 预测输入快照 → 输入序列 | 1:N | 不可空 | 级联删除 | INV-03 |
| REL-15 | 预测输入快照 → 预测结果 | 1:N | 不可空 | 限制删除 | REQ-07 |
| REL-16 | 预测模型 → 模型评估 | 1:N | 不可空 | 限制删除 | REQ-09 |
| REL-17 | 预测结果 → 预警 | 1:N | 可空（也可只引用统计快照） | 无操作 | REQ-08 |
| REL-18 | 课程 → 课程—知识点 | 1:N | 不可空 | 级联删除 | REQ-10 |
| REL-19 | 知识技能点 → 课程—知识点 | 1:N | 不可空 | 限制删除 | REQ-10 |
| REL-20 | 知识技能点 → 技能—知识点 | 1:N | 不可空 | 限制删除 | REQ-10 |
| REL-21 | 技能 → 技能—知识点 | 1:N | 不可空 | 限制删除 | REQ-10 |
| REL-22 | 案例资源 → 资源—知识点 | 1:N | 不可空 | 级联删除 | REQ-12 |
| REL-23 | 调整建议 → 建议依据 | 1:N | 不可空 | 级联删除 | INV-05 |
| REL-24 | 调整建议 → 建议评审 | 1:N | 不可空 | 级联删除 | REQ-11 |
| REL-25 | 调整建议 → 配套项目 | 1:N | 不可空 | 级联删除 | REQ-11 |
| REL-26 | 用户 ↔ 角色 | N:M（经用户角色） | 不可空 | 级联删除 | REQ-14 |
| REL-27 | 角色 ↔ 权限 | N:M（经角色权限） | 不可空 | 级联删除 | REQ-14 |
| REL-28 | 用户 → 审计日志 | 1:N | 用户可空（系统事件） | 无操作 | REQ-13 |
| REL-29 | 技能 → 技能（合并去向） | 1:1（自引用） | 可空（未合并） | 限制删除 | REQ-05 |
| REL-30 | 覆盖导入批次 → 复核单 | 1:1 | 复核对象必填 | 限制删除 | INV-10、AC-25 |
| REL-31 | 用户 → 复核单（发起/复核） | 1:N | 发起人必填，复核人待审批 | 限制删除 | INV-10、AC-25 |
| REL-32 | 批次 → 覆盖暂存 | 1:N | 覆盖批次才有暂存行 | 随批次级联 | INV-10 |
| REL-33 | 招聘需求 → 覆盖暂存 | 1:N | 同一需求可被多次覆盖 | 限制删除 | INV-06、AC-25 |

## 6. 逻辑数据模型 (LDM)

### 6.1-A 关系型：表结构

#### TABLE-01 `data_source` 数据来源（ENTITY-01）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-001 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-002 | source_code | VARCHAR(32) | NOT NULL, UNIQUE | — | 来源编码 | REQ-01 |
| FIELD-003 | source_name | VARCHAR(128) | NOT NULL | — | 来源名称 | REQ-01 |
| FIELD-004 | source_type | ENUM('GOV_STAT','PLATFORM_PUBLIC','INDUSTRY_REPORT','SCHOOL_COOP','PURCHASED','MANUAL') | NOT NULL | — | 来源类型 | 任务书指标 2 |
| FIELD-005 | authorized | TINYINT(1) | NOT NULL | 0 | 是否已完成授权登记 | INV-07 |
| FIELD-006 | authorization_doc | VARCHAR(255) | NULL | NULL | 授权依据（文件号/链接） | INV-07 |
| FIELD-007 | authorization_date | DATE | NULL | NULL | 授权日期 | INV-07 |
| FIELD-008 | authorized_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 登记人 | INV-07 |
| FIELD-009 | compliance_note | TEXT | NULL | NULL | 合规使用说明与限制 | 任务书指标 2 |
| FIELD-010 | collector_config | JSON | NULL | NULL | 配置化采集器参数 | 任务书指标 2 |
| FIELD-011 | update_freq | ENUM('DAILY','WEEKLY','MONTHLY','QUARTERLY','YEARLY','MANUAL') | NOT NULL | 'MANUAL' | 更新频率 | 任务书指标 2 |
| FIELD-012 | status | ENUM('ACTIVE','SUSPENDED','RETIRED') | NOT NULL | 'ACTIVE' | 来源状态 | REQ-01 |

#### TABLE-02 `import_batch` 导入批次（ENTITY-02）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-013 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-014 | batch_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 批次号 | REQ-01、AC-01 |
| FIELD-015 | source_id | BIGINT UNSIGNED | NOT NULL, FK → data_source.id | — | 数据来源 | INV-07 |
| FIELD-016 | import_mode | ENUM('COLLECTOR','TEMPLATE','API','MANUAL') | NOT NULL | — | 导入方式 | 任务书指标 2 |
| FIELD-017 | file_name | VARCHAR(255) | NULL | NULL | 原始文件名 | REQ-03 |
| FIELD-018 | file_hash | CHAR(64) | NULL | NULL | 原始文件摘要 | REQ-03 |
| FIELD-019 | total_rows | INT UNSIGNED | NOT NULL | 0 | 提交行数 | REQ-01 |
| FIELD-020 | success_rows | INT UNSIGNED | NOT NULL | 0 | 成功行数 | REQ-01 |
| FIELD-021 | failed_rows | INT UNSIGNED | NOT NULL | 0 | 失败行数 | REQ-01 |
| FIELD-022 | duplicate_rows | INT UNSIGNED | NOT NULL | 0 | 合并的重复行数 | REQ-02、AC-03 |
| FIELD-023 | status | ENUM('PENDING','VALIDATING','IMPORTED','PARTIAL','REJECTED','ROLLED_BACK') | NOT NULL | 'PENDING' | 批次状态 | REQ-01、INV-07 |
| FIELD-024 | reject_reason | VARCHAR(255) | NULL | NULL | 拒绝原因 | AC-02 |
| FIELD-025 | operator_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 操作人 | INV-01 |
| FIELD-026 | started_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 开始时间 | INV-01 |

#### TABLE-03 `enterprise` 企业（ENTITY-03）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-027 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-028 | enterprise_name | VARCHAR(200) | NOT NULL | — | 企业名称 | REQ-01 |
| FIELD-029 | unified_code | VARCHAR(18) | NULL, UNIQUE | NULL | 统一社会信用代码 | 指标 2 |
| FIELD-030 | region_province | VARCHAR(20) | NOT NULL | — | 省（枚举） | 指标 2、AC-12 |
| FIELD-031 | region_city | VARCHAR(20) | NOT NULL | — | 市（枚举） | 指标 2、AC-12 |
| FIELD-032 | industry_code | VARCHAR(20) | NOT NULL | 'SOFTWARE_IT' | 行业编码 | 指标 2 |
| FIELD-033 | scale | ENUM('MICRO','SMALL','MEDIUM','LARGE','UNKNOWN') | NOT NULL | 'UNKNOWN' | 企业规模 | 指标 2 |
| FIELD-034 | business_scope | TEXT | NULL | NULL | 经营范围 | 归纳 |
| FIELD-035 | source_id | BIGINT UNSIGNED | NOT NULL, FK → data_source.id | — | 来源 | INV-01 |
| FIELD-036 | batch_id | BIGINT UNSIGNED | NULL, FK → import_batch.id | NULL | 导入批次 | INV-01 |
| FIELD-037 | imported_at | DATETIME(3) | NOT NULL | — | 入库时间 | INV-01 |
| FIELD-038 | imported_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 入库操作人 | INV-01 |
| FIELD-039 | data_status | ENUM('ACTIVE','PENDING_COMPLETE','MERGED','DELETED') | NOT NULL | 'PENDING_COMPLETE' | 数据状态（逻辑失效） | INV-06 |
| FIELD-040 | quality_score | DECIMAL(5,2) | NULL | NULL | 质量评分 0–100 | 指标 2 |
| FIELD-041 | merged_into_id | BIGINT UNSIGNED | NULL, FK → enterprise.id | NULL | 合并去向 | AC-03 |

#### TABLE-04 `job` 岗位（ENTITY-04）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-042 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-043 | enterprise_id | BIGINT UNSIGNED | NOT NULL, FK → enterprise.id | — | 所属企业 | REQ-01 |
| FIELD-044 | job_name | VARCHAR(200) | NOT NULL | — | 原始岗位名称 | REQ-01 |
| FIELD-045 | job_name_norm | VARCHAR(200) | NOT NULL | — | 归一化岗位名称（去重键） | REQ-02 |
| FIELD-046 | job_family | VARCHAR(64) | NULL | NULL | 岗位族 | 归纳 |
| FIELD-047 | description | TEXT | NULL | NULL | 岗位职责原文 | REQ-04 |
| FIELD-048 | requirement | TEXT | NULL | NULL | 任职要求原文 | REQ-04 |
| FIELD-049 | region_province | VARCHAR(20) | NOT NULL | — | 省 | 指标 2 |
| FIELD-050 | region_city | VARCHAR(20) | NOT NULL | — | 市 | 指标 2 |
| FIELD-051 | source_id | BIGINT UNSIGNED | NOT NULL, FK → data_source.id | — | 来源 | INV-01 |
| FIELD-052 | batch_id | BIGINT UNSIGNED | NULL, FK → import_batch.id | NULL | 导入批次 | INV-01 |
| FIELD-053 | imported_at | DATETIME(3) | NOT NULL | — | 入库时间 | INV-01 |
| FIELD-054 | imported_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 入库操作人 | INV-01 |
| FIELD-055 | data_status | ENUM('ACTIVE','PENDING_COMPLETE','MERGED','DELETED') | NOT NULL | 'PENDING_COMPLETE' | 数据状态 | INV-06 |
| FIELD-056 | quality_score | DECIMAL(5,2) | NULL | NULL | 质量评分 | 指标 2 |
| FIELD-057 | extract_status | ENUM('NOT_STARTED','QUEUED','RUNNING','DONE','FAILED') | NOT NULL | 'NOT_STARTED' | 抽取状态 | REQ-04 |

#### TABLE-05 `job_posting` 招聘需求（ENTITY-05）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-058 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-059 | job_id | BIGINT UNSIGNED | NOT NULL, FK → job.id | — | 对应岗位 | REQ-01 |
| FIELD-060 | external_id | VARCHAR(128) | NULL | NULL | 来源站内 ID | REQ-02 |
| FIELD-061 | source_id | BIGINT UNSIGNED | NOT NULL, FK → data_source.id | — | 来源 | INV-01 |
| FIELD-062 | batch_id | BIGINT UNSIGNED | NOT NULL, FK → import_batch.id | — | 导入批次 | INV-01 |
| FIELD-063 | region_province | VARCHAR(20) | NOT NULL | — | 省 | 指标 2 |
| FIELD-064 | region_city | VARCHAR(20) | NOT NULL | — | 市 | 指标 2 |
| FIELD-065 | education | ENUM('UNLIMITED','JUNIOR','HIGH_SCHOOL','SECONDARY','COLLEGE','BACHELOR','MASTER','DOCTOR','EMBA') | NOT NULL | 'UNLIMITED' | 学历要求（归一后） | 指标 2、智联数据集 |
| FIELD-066 | experience_min | TINYINT UNSIGNED | NULL | NULL | 经验下限（年） | 指标 2 |
| FIELD-067 | experience_max | TINYINT UNSIGNED | NULL | NULL | 经验上限（年） | 指标 2 |
| FIELD-068 | salary_min | INT UNSIGNED | NULL | NULL | 薪资下限（元/月） | 指标 2 |
| FIELD-069 | salary_max | INT UNSIGNED | NULL | NULL | 薪资上限（元/月） | 指标 2 |
| FIELD-070 | salary_negotiable | TINYINT(1) | NOT NULL | 0 | 是否面议 | 指标 2 |
| FIELD-071 | headcount | SMALLINT UNSIGNED | NULL | NULL | 招聘人数 | 指标 2 |
| FIELD-072 | publish_date | DATE | NULL | NULL | 发布时间 | 指标 2 |
| FIELD-073 | expire_date | DATE | NULL | NULL | 截止时间 | 归纳 |
| FIELD-074 | posting_url | VARCHAR(500) | NULL | NULL | 原始链接 | 指标 2 |
| FIELD-075 | status | ENUM('ACTIVE','CLOSED','EXPIRED') | NOT NULL | 'ACTIVE' | 需求状态 | 归纳 |
| FIELD-076 | imported_at | DATETIME(3) | NOT NULL | — | 入库时间 | INV-01 |
| FIELD-077 | imported_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 入库操作人 | INV-01 |

#### TABLE-06 `skill` 技能（ENTITY-06）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-078 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-079 | skill_code | VARCHAR(20) | NOT NULL, UNIQUE | — | 技能编码 | REQ-05 |
| FIELD-080 | skill_name | VARCHAR(100) | NOT NULL, UNIQUE | — | 标准名称 | REQ-05 |
| FIELD-081 | skill_type | ENUM('TECH','TOOL','ENGINEERING','DOMAIN','GENERAL') | NOT NULL | — | 技能类型 | 指标 2、D2 |
| FIELD-082 | category_code | VARCHAR(32) | NOT NULL | — | 分类编码（枚举） | REQ-05 |
| FIELD-083 | definition | VARCHAR(500) | NULL | NULL | 定义 | REQ-05 |
| FIELD-084 | status | ENUM('PENDING','ACTIVE','MERGED','DISABLED') | NOT NULL | 'PENDING' | 状态 | REQ-05 |
| FIELD-085 | merged_into_id | BIGINT UNSIGNED | NULL, FK → skill.id | NULL | 合并去向 | AC-11 |
| FIELD-086 | source_id | BIGINT UNSIGNED | NOT NULL, FK → data_source.id | — | 来源 | INV-01 |
| FIELD-087 | batch_id | BIGINT UNSIGNED | NULL, FK → import_batch.id | NULL | 批次 | INV-01 |
| FIELD-088 | imported_at | DATETIME(3) | NOT NULL | — | 入库时间 | INV-01 |
| FIELD-089 | imported_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 操作人 | INV-01 |
| FIELD-090 | version_no | INT UNSIGNED | NOT NULL | 1 | 当前版本号 | INV-06 |

#### TABLE-07 `skill_alias` 技能同义映射（ENTITY-07）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-091 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-092 | skill_id | BIGINT UNSIGNED | NOT NULL, FK → skill.id | — | 标准技能 | REQ-05 |
| FIELD-093 | alias_name | VARCHAR(100) | NOT NULL | — | 别名原文 | REQ-05 |
| FIELD-094 | alias_type | ENUM('SYNONYM','ABBR','TYPO','EN','ZH') | NOT NULL | 'SYNONYM' | 别名类型 | REQ-05 |
| FIELD-095 | merge_source | ENUM('IMPORT','AI','MANUAL') | NOT NULL | 'MANUAL' | 归并来源 | AC-11 |
| FIELD-096 | operator_id | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 操作人 | AC-10 |
| FIELD-097 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-08 `job_skill` 岗位—技能要求（ENTITY-08）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-098 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-099 | job_id | BIGINT UNSIGNED | NOT NULL, FK → job.id | — | 岗位 | REQ-04 |
| FIELD-100 | skill_id | BIGINT UNSIGNED | NOT NULL, FK → skill.id | — | 技能 | REQ-04 |
| FIELD-101 | posting_id | BIGINT UNSIGNED | NULL, FK → job_posting.id | NULL | 来源招聘需求 | REQ-04 |
| FIELD-102 | requirement_level | ENUM('MUST','NICE','MENTION') | NOT NULL | 'MENTION' | 必须/加分/仅提及 | REQ-04 |
| FIELD-103 | extract_source | ENUM('AI','MANUAL','IMPORT') | NOT NULL | 'MANUAL' | 产生方式 | REQ-04 |
| FIELD-104 | confidence | DECIMAL(4,3) | NULL | NULL | 抽取置信度 0–1 | INV-04、AC-09 |
| FIELD-105 | field_risk | ENUM('KEY','LOW') | NOT NULL | 'KEY' | 关键/低风险字段 | INV-04、TBD-05 |
| FIELD-106 | review_status | ENUM('PENDING','APPROVED','REJECTED','AUTO_APPROVED') | NOT NULL | 'PENDING' | 复核状态 | INV-04、AC-08 |
| FIELD-107 | review_note | VARCHAR(255) | NULL | NULL | 复核说明 | AC-10 |
| FIELD-108 | model_version | VARCHAR(64) | NULL | NULL | 抽取模型版本 | INV-04 |
| FIELD-109 | reviewed_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 复核人 | AC-10 |
| FIELD-110 | reviewed_at | DATETIME(3) | NULL | NULL | 复核时间 | AC-10 |
| FIELD-111 | stat_eligible | TINYINT(1) | GENERATED ALWAYS AS (review_status IN ('APPROVED','AUTO_APPROVED')) STORED | — | 是否可进统计 | INV-04、AC-08 |
| FIELD-112 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-09 `record_version` 记录版本（ENTITY-09）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-113 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-114 | entity_type | ENUM('ENTERPRISE','JOB','POSTING','SKILL','COURSE','KNOWLEDGE_POINT','CASE_RESOURCE','PROPOSAL') | NOT NULL | — | 实体类型 | INV-06 |
| FIELD-115 | entity_id | BIGINT UNSIGNED | NOT NULL | — | 实体主键（多态） | INV-06 |
| FIELD-116 | version_no | INT UNSIGNED | NOT NULL | — | 版本号 | INV-06 |
| FIELD-117 | snapshot | JSON | NOT NULL | — | 变更后完整快照 | AC-06 |
| FIELD-118 | changed_fields | JSON | NULL | NULL | 变更字段列表 | AC-06 |
| FIELD-119 | change_type | ENUM('CREATE','UPDATE','MERGE','DELETE') | NOT NULL | — | 变更类型 | AC-03、AC-06 |
| FIELD-120 | batch_id | BIGINT UNSIGNED | NULL, FK → import_batch.id | NULL | 关联批次 | INV-01 |
| FIELD-121 | operator_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 操作人 | AC-06 |
| FIELD-122 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 变更时间 | AC-06 |

#### TABLE-10 `quality_issue` 数据质量问题（ENTITY-10）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-123 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-124 | entity_type | VARCHAR(32) | NOT NULL | — | 实体类型 | REQ-02 |
| FIELD-125 | entity_id | BIGINT UNSIGNED | NOT NULL | — | 实体主键 | REQ-02 |
| FIELD-126 | batch_id | BIGINT UNSIGNED | NULL, FK → import_batch.id | NULL | 批次 | REQ-02 |
| FIELD-127 | issue_type | ENUM('MISSING','DUPLICATE','OUTLIER','CONFLICT','STALE','UNVERIFIABLE_SOURCE') | NOT NULL | — | 问题类型 | 指标 2、AC-04 |
| FIELD-128 | severity | ENUM('LOW','MEDIUM','HIGH') | NOT NULL | 'MEDIUM' | 严重度 | REQ-02 |
| FIELD-129 | field_name | VARCHAR(64) | NULL | NULL | 涉及字段 | AC-04 |
| FIELD-130 | description | VARCHAR(500) | NULL | NULL | 问题描述 | REQ-02 |
| FIELD-131 | status | ENUM('OPEN','PROCESSING','RESOLVED','IGNORED') | NOT NULL | 'OPEN' | 处理状态 | REQ-02 |
| FIELD-132 | resolution | VARCHAR(500) | NULL | NULL | 处理结果 | 指标 2 |
| FIELD-133 | handler_id | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 处理人 | REQ-02 |
| FIELD-134 | handled_at | DATETIME(3) | NULL | NULL | 处理时间 | REQ-02 |

#### TABLE-11 `extract_task` AI 抽取任务（ENTITY-11）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-135 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-136 | task_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 任务号 | 归纳 |
| FIELD-137 | task_type | ENUM('SKILL_EXTRACT','TAG_MERGE','STAT_BUILD','FORECAST','REPORT') | NOT NULL | 'SKILL_EXTRACT' | 任务类型 | REQ-04、任务书异步 |
| FIELD-138 | target_scope | JSON | NOT NULL | — | 目标范围（批次/岗位 ID） | REQ-04 |
| FIELD-139 | model_version | VARCHAR(64) | NULL | NULL | 模型版本 | INV-04 |
| FIELD-140 | status | ENUM('QUEUED','RUNNING','SUCCEEDED','FAILED','CANCELLED') | NOT NULL | 'QUEUED' | 任务状态 | 任务书异步 |
| FIELD-141 | total_count | INT UNSIGNED | NOT NULL | 0 | 总条数 | 归纳 |
| FIELD-142 | processed_count | INT UNSIGNED | NOT NULL | 0 | 已处理条数 | 归纳 |
| FIELD-143 | failed_count | INT UNSIGNED | NOT NULL | 0 | 失败条数 | 归纳 |
| FIELD-144 | error_message | VARCHAR(1000) | NULL | NULL | 失败原因 | 归纳 |
| FIELD-145 | operator_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 发起人 | REQ-04 |
| FIELD-146 | started_at | DATETIME(3) | NULL | NULL | 开始时间 | 归纳 |
| FIELD-147 | finished_at | DATETIME(3) | NULL | NULL | 结束时间 | 归纳 |

#### TABLE-12 `extract_result` 抽取结果（ENTITY-12）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-148 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-149 | task_id | BIGINT UNSIGNED | NOT NULL, FK → extract_task.id | — | 所属任务 | REQ-04 |
| FIELD-150 | job_id | BIGINT UNSIGNED | NOT NULL, FK → job.id | — | 岗位 | REQ-04 |
| FIELD-151 | posting_id | BIGINT UNSIGNED | NULL, FK → job_posting.id | NULL | 招聘需求 | REQ-04 |
| FIELD-152 | candidate_text | VARCHAR(200) | NOT NULL | — | 原文片段 | REQ-04、AC-07 |
| FIELD-153 | skill_id | BIGINT UNSIGNED | NULL, FK → skill.id | NULL | 归并后的技能 | REQ-05 |
| FIELD-154 | candidate_type | ENUM('TECH','TOOL','ENGINEERING','DOMAIN','GENERAL') | NULL | NULL | 候选类型 | AC-07 |
| FIELD-155 | confidence | DECIMAL(4,3) | NULL | NULL | 置信度 | AC-09 |
| FIELD-156 | field_risk | ENUM('KEY','LOW') | NOT NULL | 'KEY' | 关键/低风险字段 | INV-04 |
| FIELD-157 | review_status | ENUM('PENDING','APPROVED','REJECTED','AUTO_APPROVED') | NOT NULL | 'PENDING' | 复核状态 | AC-08、AC-09 |
| FIELD-158 | review_note | VARCHAR(255) | NULL | NULL | 复核说明 | AC-10 |
| FIELD-159 | model_version | VARCHAR(64) | NOT NULL | — | 抽取模型版本 | INV-04 |
| FIELD-160 | reviewed_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 复核人 | AC-10 |
| FIELD-161 | reviewed_at | DATETIME(3) | NULL | NULL | 复核时间 | AC-10 |
| FIELD-433 | prompt_version | VARCHAR(40) | NOT NULL | 'job-skill-extract@1.0.0' | 抽取所用提示词版本，用于按版本重放 | AC-26 |
| FIELD-434 | input_hash | CHAR(64) | NULL | NULL | 输入指纹（SHA-256），与版本、模型版本共同定位一次调用 | AC-26 |

#### TABLE-13 `stat_snapshot` 统计快照（ENTITY-13）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-162 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-163 | snapshot_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 快照号 | REQ-06 |
| FIELD-164 | metric_code | ENUM('JOB_HEAT','SKILL_HEAT','SKILL_TREND','SKILL_ASSOC','COURSE_COVERAGE','POSTING_TREND') | NOT NULL | — | 指标编码（JOB_HEAT 为岗位月度热度，POSTING_TREND 为招聘需求月度趋势） | REQ-06 |
| FIELD-165 | scope | JSON | NOT NULL | — | 范围（区域/行业/岗位族） | REQ-06、AC-12 |
| FIELD-166 | window_start | DATE | NOT NULL | — | 时间窗口起 | REQ-06 |
| FIELD-167 | window_end | DATE | NOT NULL | — | 时间窗口止 | REQ-06 |
| FIELD-168 | caliber_note | TEXT | NOT NULL | — | 统计口径说明 | REQ-06 |
| FIELD-169 | source_batch_ids | JSON | NOT NULL | — | 参与计算的批次 | AC-12 |
| FIELD-170 | status | ENUM('BUILDING','READY','FAILED','SUPERSEDED','DELETED') | NOT NULL | 'BUILDING' | 状态；DELETED 为逻辑删除，保留结果与审计引用 | REQ-06 |
| FIELD-171 | built_at | DATETIME(3) | NULL | NULL | 生成时间 | REQ-06 |
| FIELD-172 | operator_id | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 发起人 | REQ-06 |
| FIELD-173 | previous_snapshot_id | BIGINT UNSIGNED | NULL, FK → stat_snapshot.id | NULL | 口径变更前快照 | REQ-06 |

#### TABLE-14 `stat_result` 统计结果（ENTITY-14）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-174 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-175 | snapshot_id | BIGINT UNSIGNED | NOT NULL, FK → stat_snapshot.id | — | 统计快照 | REQ-06 |
| FIELD-176 | entity_type | ENUM('JOB','SKILL','JOB_SKILL','REGION') | NOT NULL | — | 统计对象类型（REGION 为区域汇总，entity_id=0） | REQ-06 |
| FIELD-177 | entity_id | BIGINT UNSIGNED | NOT NULL | — | 对象主键 | REQ-06 |
| FIELD-178 | region_code | VARCHAR(20) | NOT NULL | — | 区域编码 | 指标 2 |
| FIELD-179 | period | DATE | NOT NULL | — | 统计周期（当前按招聘发布月份取当月 1 日） | REQ-06 |
| FIELD-180 | metric_value | DECIMAL(18,4) | NOT NULL | — | 指标值 | REQ-06 |
| FIELD-181 | rank_no | INT UNSIGNED | NULL | NULL | 排名 | REQ-08 |
| FIELD-182 | extra | JSON | NULL | NULL | 关联/趋势附加指标 | REQ-06 |

#### TABLE-15 `forecast_model` 预测模型版本（ENTITY-15）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-183 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-184 | model_code | VARCHAR(40) | NOT NULL | — | 模型编码 | REQ-07 |
| FIELD-185 | model_name | VARCHAR(100) | NOT NULL | — | 模型名称 | REQ-07 |
| FIELD-186 | version | VARCHAR(32) | NOT NULL | — | 版本号 | REQ-07、INV-03 |
| FIELD-187 | algorithm | VARCHAR(100) | NOT NULL | — | 算法说明 | REQ-07 |
| FIELD-188 | param_json | JSON | NULL | NULL | 超参数 | REQ-07、AC-16 |
| FIELD-189 | eval_metric | JSON | NULL | NULL | 评估指标 | REQ-09 |
| FIELD-190 | status | ENUM('TRAINING','ACTIVE','RETIRED','FAILED') | NOT NULL | 'TRAINING' | 状态 | REQ-09 |
| FIELD-191 | trained_at | DATETIME(3) | NULL | NULL | 训练完成时间 | REQ-09 |
| FIELD-192 | created_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 创建人 | REQ-09 |
| FIELD-193 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |
| FIELD-194 | note | VARCHAR(500) | NULL | NULL | 适用条件与局限 | REQ-07 |

#### TABLE-16 `forecast_snapshot` 预测输入快照（ENTITY-16）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-195 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-196 | snapshot_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 快照号 | INV-03 |
| FIELD-197 | model_id | BIGINT UNSIGNED | NOT NULL, FK → forecast_model.id | — | 模型版本 | INV-03 |
| FIELD-198 | scope | JSON | NOT NULL | — | 预测范围 | REQ-07 |
| FIELD-199 | horizon_years | TINYINT UNSIGNED | NOT NULL | 2 | 预测年数（1–2） | ASM-04 |
| FIELD-200 | data_cutoff_date | DATE | NOT NULL | — | 数据截止日 | INV-03 |
| FIELD-201 | source_batch_ids | JSON | NOT NULL | — | 参与批次 | INV-03、AC-16 |
| FIELD-202 | row_count | INT UNSIGNED | NOT NULL | 0 | 序列条数 | INV-03 |
| FIELD-203 | snapshot_hash | CHAR(64) | NOT NULL | — | 快照内容摘要 | AC-16 |
| FIELD-204 | status | ENUM('BUILT','FROZEN') | NOT NULL | 'BUILT' | 快照状态 | INV-03 |
| FIELD-205 | created_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 创建人 | INV-03 |
| FIELD-206 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | INV-03 |
| FIELD-207 | min_sample_note | VARCHAR(255) | NULL | NULL | 最低样本量说明 | AC-14、TBD-06 |

#### TABLE-17 `forecast_input_series` 预测输入序列（ENTITY-17）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-208 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-209 | snapshot_id | BIGINT UNSIGNED | NOT NULL, FK → forecast_snapshot.id | — | 输入快照 | INV-03 |
| FIELD-210 | entity_type | ENUM('JOB','SKILL','REGION') | NOT NULL | — | 预测对象类型 | REQ-07 |
| FIELD-211 | entity_id | BIGINT UNSIGNED | NOT NULL | — | 对象主键 | REQ-07 |
| FIELD-212 | region_code | VARCHAR(20) | NOT NULL | — | 区域 | REQ-07 |
| FIELD-213 | period | DATE | NOT NULL | — | 周期 | REQ-07 |
| FIELD-214 | metric_value | DECIMAL(18,4) | NOT NULL | — | 指标值 | REQ-07 |
| FIELD-215 | source_batch_ids | JSON | NULL | NULL | 该序列涉及的批次 | AC-16 |

#### TABLE-18 `forecast_result` 预测结果（ENTITY-18）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-216 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-217 | snapshot_id | BIGINT UNSIGNED | NOT NULL, FK → forecast_snapshot.id | — | 输入快照 | INV-03 |
| FIELD-218 | entity_type | ENUM('JOB','SKILL','REGION') | NOT NULL | — | 对象类型 | REQ-07 |
| FIELD-219 | entity_id | BIGINT UNSIGNED | NOT NULL | — | 对象主键 | REQ-07 |
| FIELD-220 | region_code | VARCHAR(20) | NOT NULL | — | 区域 | REQ-07 |
| FIELD-221 | forecast_year | SMALLINT UNSIGNED | NOT NULL | — | 预测年度 | REQ-07 |
| FIELD-222 | value | DECIMAL(18,4) | NULL | NULL | 预测值（数据不足时为空） | AC-14 |
| FIELD-223 | lower_bound | DECIMAL(18,4) | NULL | NULL | 区间下界 | AC-13 |
| FIELD-224 | upper_bound | DECIMAL(18,4) | NULL | NULL | 区间上界 | AC-13 |
| FIELD-225 | method_note | VARCHAR(500) | NOT NULL | — | 方法说明 | AC-13、INV-03 |
| FIELD-226 | status | ENUM('DRAFT','PUBLISHED','INVALID') | NOT NULL | 'DRAFT' | 状态 | REQ-07、REQ-09 |
| FIELD-227 | published_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 发布人 | REQ-07 |
| FIELD-228 | published_at | DATETIME(3) | NULL | NULL | 发布时间 | REQ-07 |
| FIELD-229 | recompute_value | DECIMAL(18,4) | NULL | NULL | 复算值 | AC-16 |
| FIELD-230 | recompute_diff | DECIMAL(12,6) | NULL | NULL | 复算差异 | AC-16 |
| FIELD-231 | insufficient_flag | TINYINT(1) | NOT NULL | 0 | 样本不足标记 | AC-14 |

#### TABLE-19 `alert` 预警（ENTITY-19）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-232 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-233 | alert_type | ENUM('SKILL_SURGE','SKILL_DECLINE','JOB_DEMAND_RISE','JOB_DEMAND_FALL','DATA_GAP','MODEL_DRIFT') | NOT NULL | — | 预警类型 | REQ-08 |
| FIELD-234 | entity_type | ENUM('JOB','SKILL','REGION') | NOT NULL | — | 对象类型 | REQ-08 |
| FIELD-235 | entity_id | BIGINT UNSIGNED | NULL | NULL | 对象主键 | REQ-08 |
| FIELD-236 | region_code | VARCHAR(20) | NULL | NULL | 区域 | REQ-08 |
| FIELD-237 | direction | ENUM('UP','DOWN') | NOT NULL | — | 变化方向 | AC-15 |
| FIELD-238 | magnitude | DECIMAL(10,4) | NOT NULL | — | 变化幅度 | AC-15 |
| FIELD-239 | threshold_json | JSON | NOT NULL | — | 触发阈值 | REQ-08、TBD-06 |
| FIELD-240 | basis | TEXT | NOT NULL | — | 判断依据 | AC-15 |
| FIELD-241 | stat_snapshot_id | BIGINT UNSIGNED | NULL, FK → stat_snapshot.id | NULL | 依据统计快照 | AC-15 |
| FIELD-242 | forecast_result_id | BIGINT UNSIGNED | NULL, FK → forecast_result.id | NULL | 依据预测结果 | AC-15 |
| FIELD-243 | status | ENUM('OPEN','ACKED','CLOSED','FALSE_POSITIVE') | NOT NULL | 'OPEN' | 处理状态 | REQ-08 |
| FIELD-244 | closed_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 关闭人 | REQ-08 |
| FIELD-245 | closed_at | DATETIME(3) | NULL | NULL | 关闭时间 | REQ-08 |
| FIELD-246 | close_reason | VARCHAR(255) | NULL | NULL | 关闭原因 | REQ-08 |

#### TABLE-20 `forecast_eval` 模型评估（ENTITY-20）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-247 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-248 | model_id | BIGINT UNSIGNED | NOT NULL, FK → forecast_model.id | — | 模型版本 | REQ-09 |
| FIELD-249 | snapshot_id | BIGINT UNSIGNED | NOT NULL, FK → forecast_snapshot.id | — | 输入快照 | AC-16 |
| FIELD-250 | eval_method | VARCHAR(64) | NOT NULL | — | 评估方法（如回测） | REQ-09 |
| FIELD-251 | mae | DECIMAL(12,6) | NULL | NULL | MAE | REQ-09 |
| FIELD-252 | mape | DECIMAL(12,6) | NULL | NULL | MAPE | REQ-09 |
| FIELD-253 | rmse | DECIMAL(12,6) | NULL | NULL | RMSE | REQ-09 |
| FIELD-254 | backtest_scope | JSON | NULL | NULL | 回测范围 | REQ-09 |
| FIELD-255 | diff_from_published | DECIMAL(12,6) | NULL | NULL | 与已发布结果的差异 | AC-16 |
| FIELD-256 | evaluated_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 评估时间 | REQ-09 |
| FIELD-257 | evaluated_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 评估人 | REQ-09 |

#### TABLE-21 `course` 课程（ENTITY-21）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-258 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-259 | course_code | VARCHAR(32) | NOT NULL, UNIQUE | — | 课程编码 | REQ-10 |
| FIELD-260 | course_name | VARCHAR(200) | NOT NULL | — | 课程名称 | REQ-10 |
| FIELD-261 | major_code | VARCHAR(20) | NOT NULL | 'SOFTWARE_ENG' | 所属专业 | REQ-10、D4 |
| FIELD-262 | credit | DECIMAL(4,1) | NULL | NULL | 学分 | D4 |
| FIELD-263 | hours | SMALLINT UNSIGNED | NULL | NULL | 学时 | D4 |
| FIELD-264 | description | TEXT | NULL | NULL | 课程简介 | D4 |
| FIELD-265 | status | ENUM('ACTIVE','DISABLED') | NOT NULL | 'ACTIVE' | 状态 | REQ-10 |
| FIELD-266 | version_no | INT UNSIGNED | NOT NULL | 1 | 版本号 | INV-06 |
| FIELD-267 | updated_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 最后修改人 | AC-10 |
| FIELD-268 | updated_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 最后修改时间 | 归纳 |

#### TABLE-22 `knowledge_point` 知识技能点（ENTITY-22）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-269 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-270 | kp_code | VARCHAR(32) | NOT NULL, UNIQUE | — | 知识点编码 | REQ-10 |
| FIELD-271 | kp_name | VARCHAR(200) | NOT NULL | — | 名称 | REQ-10 |
| FIELD-272 | kp_type | ENUM('KNOWLEDGE','SKILL','TOOL','ENGINEERING') | NOT NULL | — | 类型 | D4 |
| FIELD-273 | stage | ENUM('REQUIREMENT','DESIGN','CODING','TESTING','DEPLOY','MAINTENANCE') | NULL | NULL | 软件工程阶段 | D4 |
| FIELD-274 | difficulty | ENUM('BASIC','INTERMEDIATE','ADVANCED') | NULL | NULL | 难度 | D4 |
| FIELD-275 | description | VARCHAR(500) | NULL | NULL | 说明 | D4 |
| FIELD-276 | status | ENUM('ACTIVE','DISABLED') | NOT NULL | 'ACTIVE' | 状态 | REQ-10 |
| FIELD-277 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-23 `course_kp` 课程—知识点（ENTITY-23）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-278 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-279 | course_id | BIGINT UNSIGNED | NOT NULL, FK → course.id | — | 课程 | REQ-10 |
| FIELD-280 | kp_id | BIGINT UNSIGNED | NOT NULL, FK → knowledge_point.id | — | 知识点 | REQ-10 |
| FIELD-281 | coverage_level | ENUM('FULL','PARTIAL','MENTION') | NOT NULL | 'PARTIAL' | 覆盖程度 | AC-17 |
| FIELD-282 | weight | DECIMAL(4,2) | NULL | NULL | 权重 0–1 | AC-17 |
| FIELD-283 | updated_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 修改人 | AC-10 |
| FIELD-284 | updated_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 修改时间 | 归纳 |

#### TABLE-24 `skill_kp` 技能—知识点（ENTITY-24）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-285 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-286 | skill_id | BIGINT UNSIGNED | NOT NULL, FK → skill.id | — | 技能 | REQ-10 |
| FIELD-287 | kp_id | BIGINT UNSIGNED | NOT NULL, FK → knowledge_point.id | — | 知识点 | REQ-10 |
| FIELD-288 | mapping_source | ENUM('MANUAL','AI') | NOT NULL | 'MANUAL' | 映射来源 | REQ-10 |
| FIELD-289 | confidence | DECIMAL(4,3) | NULL | NULL | 置信度（AI 时） | REQ-10 |
| FIELD-290 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-25 `case_resource` 案例资源（ENTITY-25）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-291 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-292 | resource_code | VARCHAR(40) | NOT NULL, UNIQUE | — | 资源编码 | REQ-12 |
| FIELD-293 | title | VARCHAR(200) | NOT NULL | — | 标题 | REQ-12、AC-19 |
| FIELD-294 | resource_type | ENUM('CASE','PROJECT','LAB','DATASET','DOC') | NOT NULL | 'CASE' | 资源类型 | REQ-12 |
| FIELD-295 | stage | ENUM('REQUIREMENT','DESIGN','CODING','TESTING','DEPLOY','MAINTENANCE','FULL') | NOT NULL | 'FULL' | 覆盖环节 | REQ-12、D4 |
| FIELD-296 | description | TEXT | NULL | NULL | 说明 | REQ-12 |
| FIELD-297 | storage_path | VARCHAR(500) | NOT NULL | — | 存储位置 | REQ-12 |
| FIELD-298 | file_hash | CHAR(64) | NULL | NULL | 文件摘要（去重） | REQ-12 |
| FIELD-299 | file_size | BIGINT UNSIGNED | NULL | NULL | 字节数 | REQ-12 |
| FIELD-300 | mime_type | VARCHAR(100) | NULL | NULL | MIME 类型 | REQ-12 |
| FIELD-301 | version_no | INT UNSIGNED | NOT NULL | 1 | 版本号 | REQ-12、AC-19 |
| FIELD-302 | status | ENUM('DRAFT','PUBLISHED','DISABLED') | NOT NULL | 'DRAFT' | 状态 | REQ-12 |
| FIELD-303 | uploader_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 上传人 | REQ-12 |
| FIELD-304 | uploaded_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 上传时间 | REQ-12 |
| FIELD-305 | source_id | BIGINT UNSIGNED | NULL, FK → data_source.id | NULL | 来源（外部资源时） | INV-01 |

#### TABLE-26 `case_resource_kp` 资源—知识点（ENTITY-26）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-306 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-307 | resource_id | BIGINT UNSIGNED | NOT NULL, FK → case_resource.id | — | 资源 | REQ-12 |
| FIELD-308 | kp_id | BIGINT UNSIGNED | NOT NULL, FK → knowledge_point.id | — | 知识点 | REQ-12 |
| FIELD-309 | relation_note | VARCHAR(255) | NULL | NULL | 关联说明 | AC-19 |
| FIELD-310 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-27 `adjustment_proposal` 专业调整建议（ENTITY-27）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-311 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-312 | proposal_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 建议编号 | REQ-11 |
| FIELD-313 | academic_year | VARCHAR(9) | NOT NULL | — | 学年（如 2026-2027） | REQ-11 |
| FIELD-314 | proposal_type | ENUM('ADD_COURSE','REMOVE_COURSE','ADJUST_CONTENT','ADD_PROJECT','ADJUST_DIRECTION') | NOT NULL | — | 建议类型 | REQ-11 |
| FIELD-315 | title | VARCHAR(200) | NOT NULL | — | 标题 | REQ-11 |
| FIELD-316 | content | TEXT | NOT NULL | — | 建议内容 | REQ-11 |
| FIELD-317 | affected_major | VARCHAR(64) | NOT NULL | 'SOFTWARE_ENG' | 影响专业 | REQ-11 |
| FIELD-318 | affected_course_id | BIGINT UNSIGNED | NULL, FK → course.id | NULL | 影响课程 | REQ-11 |
| FIELD-319 | rationale | TEXT | NULL | NULL | 理由 | REQ-11 |
| FIELD-320 | evidence_status | ENUM('SUFFICIENT','INSUFFICIENT') | NOT NULL | 'SUFFICIENT' | 依据是否充分 | REQ-11、RSK-05 |
| FIELD-321 | review_status | ENUM('DRAFT','SUBMITTED','APPROVED','REJECTED','OBSERVED') | NOT NULL | 'DRAFT' | 评审状态 | REQ-11、TBD-02 |
| FIELD-322 | proposer_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 提出人 | REQ-11 |
| FIELD-323 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | REQ-11 |
| FIELD-324 | published_at | DATETIME(3) | NULL | NULL | 发布/归档时间 | REQ-11 |
| FIELD-325 | version_no | INT UNSIGNED | NOT NULL | 1 | 版本号 | INV-06 |
| FIELD-326 | previous_version_id | BIGINT UNSIGNED | NULL, FK → adjustment_proposal.id | NULL | 上一版本 | REQ-11 |

#### TABLE-28 `proposal_evidence` 建议依据（ENTITY-28）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-327 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-328 | proposal_id | BIGINT UNSIGNED | NOT NULL, FK → adjustment_proposal.id | — | 建议 | INV-05 |
| FIELD-329 | evidence_type | ENUM('STAT','FORECAST','COURSE_GAP','DATA') | NOT NULL | — | 依据类型 | INV-05、AC-18 |
| FIELD-330 | stat_snapshot_id | BIGINT UNSIGNED | NULL, FK → stat_snapshot.id | NULL | 统计快照 | AC-18 |
| FIELD-331 | forecast_result_id | BIGINT UNSIGNED | NULL, FK → forecast_result.id | NULL | 预测结果 | AC-18 |
| FIELD-332 | record_version_id | BIGINT UNSIGNED | NULL, FK → record_version.id | NULL | 原始数据版本 | AC-18 |
| FIELD-333 | note | VARCHAR(500) | NULL | NULL | 说明 | AC-18 |
| FIELD-334 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-29 `proposal_review` 建议评审（ENTITY-29）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-335 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-336 | proposal_id | BIGINT UNSIGNED | NOT NULL, FK → adjustment_proposal.id | — | 建议 | REQ-11 |
| FIELD-337 | reviewer_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 评审人 | REQ-11、TBD-02 |
| FIELD-338 | decision | ENUM('APPROVE','REJECT','OBSERVE') | NOT NULL | — | 评审结论 | REQ-11 |
| FIELD-339 | comment | TEXT | NULL | NULL | 评审意见 | REQ-11 |
| FIELD-340 | reviewed_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 评审时间 | REQ-11 |
| FIELD-341 | round_no | TINYINT UNSIGNED | NOT NULL | 1 | 评审轮次 | REQ-11 |

#### TABLE-30 `project_item` 配套项目清单（ENTITY-30）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-342 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-343 | proposal_id | BIGINT UNSIGNED | NOT NULL, FK → adjustment_proposal.id | — | 所属建议 | REQ-11 |
| FIELD-344 | item_name | VARCHAR(200) | NOT NULL | — | 项目名称 | REQ-11 |
| FIELD-345 | description | TEXT | NULL | NULL | 项目说明 | REQ-11 |
| FIELD-346 | deliverable | VARCHAR(500) | NULL | NULL | 交付物 | REQ-11 |
| FIELD-347 | due_date | DATE | NULL | NULL | 截止时间 | REQ-11 |
| FIELD-348 | owner_id | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 负责人 | REQ-11 |
| FIELD-349 | status | ENUM('PLANNED','IN_PROGRESS','DONE','CANCELLED') | NOT NULL | 'PLANNED' | 状态 | REQ-11 |
| FIELD-350 | sort_no | SMALLINT UNSIGNED | NOT NULL | 1 | 排序 | REQ-11 |
| FIELD-351 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-31 `sys_user` 用户（ENTITY-31）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-352 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-353 | username | VARCHAR(64) | NOT NULL, UNIQUE | — | 登录名 | REQ-14 |
| FIELD-354 | display_name | VARCHAR(64) | NOT NULL | — | 姓名 | REQ-14 |
| FIELD-355 | password_hash | VARCHAR(255) | NOT NULL | — | 口令散列 | REQ-14 |
| FIELD-356 | email | VARCHAR(128) | NULL | NULL | 邮箱 | REQ-14 |
| FIELD-357 | phone | VARCHAR(32) | NULL | NULL | 手机号（展示掩码） | REQ-14 |
| FIELD-358 | dept | VARCHAR(64) | NULL | NULL | 部门 | REQ-14 |
| FIELD-359 | status | ENUM('ACTIVE','LOCKED','DISABLED') | NOT NULL | 'ACTIVE' | 状态 | REQ-14 |
| FIELD-360 | last_login_at | DATETIME(3) | NULL | NULL | 最后登录 | REQ-13 |
| FIELD-361 | failed_login_count | SMALLINT UNSIGNED | NOT NULL | 0 | 连续失败次数 | REQ-14 |
| FIELD-362 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |
| FIELD-363 | updated_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) | 更新时间 | 归纳 |

#### TABLE-32 `sys_role` 角色（ENTITY-32）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-364 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-365 | role_code | VARCHAR(32) | NOT NULL, UNIQUE | — | 角色编码 | REQ-14 |
| FIELD-366 | role_name | VARCHAR(64) | NOT NULL | — | 角色名称 | REQ-14 |
| FIELD-367 | role_type | ENUM('SYSTEM_ADMIN','SAFETY_ADMIN','AUDITOR','MAJOR_LEAD','TEACHER','ANALYST') | NOT NULL | — | 角色类型 | REQ-14、任务书表 7-7 |
| FIELD-368 | built_in | TINYINT(1) | NOT NULL | 0 | 是否内置角色 | 归纳 |
| FIELD-369 | description | VARCHAR(255) | NULL | NULL | 说明 | 归纳 |
| FIELD-370 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

#### TABLE-33 `sys_permission` 权限（ENTITY-33）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-371 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-372 | perm_code | VARCHAR(64) | NOT NULL, UNIQUE | — | 权限编码 | REQ-14 |
| FIELD-373 | perm_name | VARCHAR(100) | NOT NULL | — | 权限名称 | REQ-14 |
| FIELD-374 | module | VARCHAR(32) | NOT NULL | — | 所属模块 | REQ-14 |
| FIELD-375 | action | VARCHAR(32) | NOT NULL | — | 操作类型 | REQ-14 |
| FIELD-376 | description | VARCHAR(255) | NULL | NULL | 说明 | 归纳 |

#### TABLE-34 `sys_user_role` 用户角色（ENTITY-34）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-377 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-378 | user_id | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 用户 | REQ-14 |
| FIELD-379 | role_id | BIGINT UNSIGNED | NOT NULL, FK → sys_role.id | — | 角色 | REQ-14 |
| FIELD-380 | granted_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 授予人 | REQ-14 |
| FIELD-381 | granted_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 授予时间 | REQ-14 |
| FIELD-382 | status | ENUM('ACTIVE','REVOKED') | NOT NULL | 'ACTIVE' | 授予状态 | REQ-14 |

#### TABLE-35 `sys_role_permission` 角色权限（ENTITY-35）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-383 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-384 | role_id | BIGINT UNSIGNED | NOT NULL, FK → sys_role.id | — | 角色 | REQ-14 |
| FIELD-385 | perm_id | BIGINT UNSIGNED | NOT NULL, FK → sys_permission.id | — | 权限 | REQ-14 |
| FIELD-386 | granted_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 授予人 | REQ-14 |
| FIELD-387 | granted_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 授予时间 | REQ-14 |

#### TABLE-36 `audit_log` 审计日志（ENTITY-36）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-388 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-389 | event_time | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 事件时间 | REQ-13 |
| FIELD-390 | user_id | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 操作人（系统事件为空） | REQ-13 |
| FIELD-391 | username | VARCHAR(64) | NULL | NULL | 操作人登录名（冗余） | REQ-13 |
| FIELD-392 | event_type | ENUM('LOGIN','LOGOUT','LOGIN_FAIL','LOGIN_LOCKED','DATA_IMPORT','DATA_EXPORT','AI_EXTRACT','AI_REVIEW','FORECAST_PUBLISH','PROPOSAL_SUBMIT','PROPOSAL_REVIEW','PERM_GRANT','PERM_REVOKE','AUDIT_REPORT_EXPORT','OTHER') | NOT NULL | — | 事件类型 | REQ-13、REQ-15 |
| FIELD-393 | object_type | VARCHAR(32) | NULL | NULL | 对象类型 | REQ-13 |
| FIELD-394 | object_id | VARCHAR(64) | NULL | NULL | 对象标识 | REQ-13 |
| FIELD-395 | result | ENUM('SUCCESS','DENIED','FAILED') | NOT NULL | — | 结果 | REQ-13、AC-20 |
| FIELD-396 | ip | VARCHAR(45) | NULL | NULL | 来源 IP | REQ-13 |
| FIELD-397 | user_agent | VARCHAR(255) | NULL | NULL | 客户端 | REQ-13 |
| FIELD-398 | detail | JSON | NULL | NULL | 事件详情（变更前后值等） | REQ-13 |
| FIELD-399 | request_id | VARCHAR(64) | NULL | NULL | 请求追踪号 | 归纳 |
| FIELD-400 | log_date | DATE | NOT NULL | CURRENT_DATE | 分区键（按年分表时用于视图） | INV-02 |

> 说明：日志按年分表 `audit_log_YYYY`，各分表结构同上。

#### TABLE-37 `review_request` 复核单（ENTITY-37）

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-401 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-402 | review_no | VARCHAR(40) | NOT NULL, UNIQUE | — | 复核单号 | INV-10、AC-25 |
| FIELD-403 | review_type | ENUM('OVERWRITE_IMPORT','PERM_CHANGE') | NOT NULL | — | 复核类型 | INV-10 |
| FIELD-404 | object_type | VARCHAR(32) | NOT NULL | — | 对象类型（IMPORT_BATCH / SYS_USER） | INV-10 |
| FIELD-405 | object_id | VARCHAR(64) | NOT NULL | — | 对象标识 | INV-10 |
| FIELD-406 | requested_by | BIGINT UNSIGNED | NOT NULL, FK → sys_user.id | — | 发起人 | INV-10 |
| FIELD-407 | reviewed_by | BIGINT UNSIGNED | NULL, FK → sys_user.id | NULL | 复核人（安全管理员） | INV-10、AC-25 |
| FIELD-408 | status | ENUM('PENDING','APPROVED','REJECTED','APPLIED') | NOT NULL | 'PENDING' | 复核状态 | INV-10、AC-25 |
| FIELD-409 | reason | VARCHAR(255) | NULL | NULL | 结论说明 | INV-10 |
| FIELD-410 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 发起时间 | INV-10 |
| FIELD-411 | reviewed_at | DATETIME(3) | NULL | NULL | 复核时间 | INV-10 |

> 说明：`PENDING → APPROVED → APPLIED` 为正常流；`PENDING → REJECTED` 终止。发起人不得自审（CONSTRAINT-33）。复核通过不直接改业务数据，由调用方服务在自己的事务内生效。

### 6.1-B 数据集适配增补（TABLE-03/05 增补字段与 TABLE-38）

> 智联招聘 2024 数据集（13,464 行 × 19 列）入库所需的增补。物理上并入 `enterprise` 与 `job_posting`；编号在全库序列末尾追加，不重排既有字段。

**TABLE-03 `enterprise` 增补**

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-412 | name_norm | VARCHAR(200) | NOT NULL | — | 企业名归一（去括号后缀与空白，企业去重键） | 智联数据集、REQ-02 |

**TABLE-05 `job_posting` 增补**

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-413 | education_raw | VARCHAR(32) | NULL | NULL | 原文学历（中专/高中/初中/EMBA 等） | 智联数据集 |
| FIELD-414 | experience_raw | VARCHAR(32) | NULL | NULL | 原文经验（如「1-3年」「不限」） | 智联数据集 |
| FIELD-415 | posting_type | ENUM('FULL_TIME','INTERNSHIP','PART_TIME','CAMPUS','OTHER') | NOT NULL | 'OTHER' | 招聘类别 | 智联数据集 |
| FIELD-416 | job_category | VARCHAR(64) | NULL | NULL | 来源初级分类（如 IT服务） | 智联数据集 |
| FIELD-417 | publish_year | SMALLINT UNSIGNED | NULL | NULL | 发布年份（趋势与归档键） | 智联数据集、AC-12 |
| FIELD-418 | dedupe_key | CHAR(32) | NOT NULL | — | 幂等键：企业名+岗位名+城市+发布日的 MD5 | INV-08、AC-27 |
| FIELD-419 | import_row_no | INT UNSIGNED | NULL | NULL | 源文件行号（溯源定位） | INV-01 |

**TABLE-38 `region_dict` 区域字典（ENTITY-38）**

| 字段编号 | 字段名 | 类型 | 约束 | 默认值 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-420 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-421 | city_name | VARCHAR(20) | NOT NULL, UNIQUE | — | 城市名（与数据源写法一致） | 指标 2 |
| FIELD-422 | province_name | VARCHAR(20) | NOT NULL | — | 所属省/直辖市 | 指标 2 |
| FIELD-423 | city_code | VARCHAR(12) | NULL | NULL | 行政区划代码 | 归纳 |
| FIELD-424 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 创建时间 | 归纳 |

> `region_dict` 为字典表，只增不改；`job_posting.region_city` 未命中字典时该行进隔离（INV-09），并在质量台账登记。

**TABLE-39 `import_overwrite_staging` 覆盖导入暂存（ENTITY-39）**

> 覆盖导入在复核前不写正式表：命中去重键的行先落暂存区，安全管理员裁决通过后才生效（INV-10、AC-25）。裁决前原 `job_posting` 不变。

| 编号 | 字段 | 类型 | 约束 | 默认 | 说明 | 来源 |
|---|---|---|---|---|---|---|
| FIELD-425 | id | BIGINT UNSIGNED | PK, AUTO_INCREMENT | — | 主键 | 归纳 |
| FIELD-426 | batch_id | BIGINT UNSIGNED | NOT NULL, FK → import_batch(id) | — | 批次 | INV-10 |
| FIELD-427 | posting_id | BIGINT UNSIGNED | NOT NULL, FK → job_posting(id) | — | 被覆盖的招聘需求 | INV-10 |
| FIELD-428 | row_no | INT UNSIGNED | NOT NULL | — | 文件行号 | INV-01 |
| FIELD-429 | payload_json | JSON | NOT NULL | — | 待生效的字段值 | INV-10 |
| FIELD-430 | status | ENUM('PENDING','APPLIED','REJECTED') | NOT NULL | 'PENDING' | 暂存状态 | AC-25 |
| FIELD-431 | created_at | DATETIME(3) | NOT NULL | CURRENT_TIMESTAMP(3) | 入队时间 | 归纳 |
| FIELD-432 | applied_at | DATETIME(3) | NULL | NULL | 生效或拒绝时间 | 归纳 |

> 暂存行与批次同生命周期：批次驳回后置 REJECTED 并保留（不物理删除，受 INV-06 版本策略约束）；暂存表只由 data-service 写入，system-service 仅通过 `/imports/{id}/review` 回调触发。

### 6.2 索引设计

| 编号 | 索引名 | 表/集合 | 字段 | 类型 | 创建依据 | 来源 |
|---|---|---|---|---|---|---|
| INDEX-01 | uk_source_code | data_source | source_code | 唯一 | 编码唯一性 | REQ-01 |
| INDEX-02 | idx_batch_source_time | import_batch | source_id, started_at | 复合 | 按来源查批次 | REQ-01 |
| INDEX-03 | uk_enterprise_code | enterprise | unified_code | 唯一 | 统一社会信用代码 | 归纳 |
| INDEX-04 | idx_enterprise_region | enterprise | region_province, region_city | 复合 | 按区域统计 | 指标 2、AC-12 |
| INDEX-05 | idx_job_enterprise | job | enterprise_id | 普通 | 企业下钻岗位 | REQ-02 |
| INDEX-06 | idx_job_norm_region | job | job_name_norm, region_province, region_city | 复合 | 岗位去重与区域聚合 | REQ-02、TBD-03 |
| INDEX-07 | uk_posting_source_ext | job_posting | source_id, external_id | 唯一 | 同源去重 | REQ-02 |
| INDEX-08 | idx_posting_job_date | job_posting | job_id, publish_date | 复合 | 岗位下钻招聘需求 | REQ-01 |
| INDEX-09 | idx_posting_region_date | job_posting | region_province, region_city, publish_date | 复合 | 区域+时间聚合 | AC-12 |
| INDEX-10 | uk_skill_name | skill | skill_name | 唯一 | 标签唯一 | REQ-05 |
| INDEX-11 | idx_skill_type_status | skill | skill_type, status | 复合 | 分类查询 | REQ-05 |
| INDEX-12 | uk_alias_skill_name | skill_alias | skill_id, alias_name | 唯一 | 别名唯一 | REQ-05 |
| INDEX-13 | uk_job_skill | job_skill | job_id, skill_id, posting_id | 唯一 | 防重复要求 | REQ-04 |
| INDEX-14 | idx_job_skill_skill | job_skill | skill_id, stat_eligible | 复合 | 技能热度统计 | REQ-06、AC-12 |
| INDEX-15 | idx_job_skill_review | job_skill | review_status, field_risk | 复合 | 复核队列 | INV-04 |
| INDEX-16 | uk_record_version | record_version | entity_type, entity_id, version_no | 唯一 | 版本唯一 | INV-06 |
| INDEX-17 | idx_quality_status | quality_issue | status, severity | 复合 | 待处理队列 | REQ-02 |
| INDEX-18 | idx_quality_batch | quality_issue | batch_id | 普通 | 批次问题回查 | REQ-02 |
| INDEX-19 | idx_task_status_type | extract_task | status, task_type | 复合 | 任务队列 | 任务书异步 |
| INDEX-20 | idx_extract_review | extract_result | review_status, field_risk | 复合 | 复核队列 | AC-08 |
| INDEX-21 | idx_extract_task | extract_result | task_id | 普通 | 任务结果回查 | REQ-04 |
| INDEX-22 | uk_stat_result | stat_result | snapshot_id, entity_type, entity_id, region_code, period | 唯一 | 结果唯一 | REQ-06 |
| INDEX-23 | idx_stat_result_entity | stat_result | entity_type, entity_id, period | 复合 | 单对象趋势 | REQ-06 |
| INDEX-24 | idx_stat_snapshot_metric | stat_snapshot | metric_code, window_start | 复合 | 快照检索 | REQ-06 |
| INDEX-25 | uk_model_code_version | forecast_model | model_code, version | 唯一 | 模型版本唯一 | REQ-07 |
| INDEX-26 | idx_forecast_series | forecast_input_series | snapshot_id, entity_type, entity_id | 复合 | 复算取序列 | AC-16 |
| INDEX-27 | uk_forecast_result | forecast_result | snapshot_id, entity_type, entity_id, region_code, forecast_year | 唯一 | 结果唯一 | REQ-07 |
| INDEX-28 | idx_forecast_published | forecast_result | status, published_at | 复合 | 已发布结果查询 | REQ-07 |
| INDEX-29 | idx_alert_status | alert | status, alert_type | 复合 | 预警清单 | REQ-08 |
| INDEX-30 | uk_course_kp | course_kp | course_id, kp_id | 唯一 | 覆盖关系唯一 | REQ-10 |
| INDEX-31 | uk_skill_kp | skill_kp | skill_id, kp_id | 唯一 | 映射唯一 | REQ-10 |
| INDEX-32 | idx_case_stage | case_resource | stage, status | 复合 | 按环节检索 | AC-19 |
| INDEX-33 | idx_proposal_year_status | adjustment_proposal | academic_year, review_status | 复合 | 年度建议清单 | REQ-11 |
| INDEX-34 | uk_user_role | sys_user_role | user_id, role_id | 唯一 | 授予唯一 | REQ-14 |
| INDEX-35 | uk_role_perm | sys_role_permission | role_id, perm_id | 唯一 | 授予唯一 | REQ-14 |
| INDEX-36 | idx_audit_user_time | audit_log | user_id, event_time | 复合 | 审计员按人筛 | REQ-13 |
| INDEX-37 | idx_audit_event_time | audit_log | event_type, event_time | 复合 | 按事件类型筛 | REQ-13、AC-22 |
| INDEX-38 | 待确认 | case_resource | title, description | 全文 | 资源全文检索（是否启用见 TBD-04） | AC-19 |
| INDEX-39 | uk_review_no | review_request | review_no | 唯一 | 复核单号唯一 | AC-25 |
| INDEX-40 | idx_review_status | review_request | status, created_at | 复合 | 待复核队列 | AC-25 |
| INDEX-41 | uk_posting_dedupe | job_posting | dedupe_key | 唯一 | 导入幂等键 | INV-08、AC-27 |
| INDEX-42 | idx_posting_year_city | job_posting | publish_year, region_city | 复合 | 年度×区域聚合 | AC-12 |
| INDEX-43 | idx_posting_type | job_posting | posting_type, publish_date | 复合 | 招聘类别趋势 | 指标 2 |
| INDEX-44 | uk_region_city | region_dict | city_name | 唯一 | 城市唯一 | 指标 2 |
| INDEX-45 | idx_extract_replay | extract_result | prompt_version, model_version, input_hash | 复合 | 按提示词版本重放 | AC-26 |
| INDEX-45 | idx_staging_batch_status | import_overwrite_staging | batch_id, status | 复合 | 复核队列回查 | INV-10、AC-25 |

> 说明：索引均按已确认查询路径建立（看板区域+时间聚合、岗位下钻、复核队列、复算取序列、审计按人与事件筛）。全文检索索引因 TBD-04 未决，标 `待确认`，不预建。

## 7. 数据完整性约束

| 编号 | 约束类型 | 名称 | 定义 | 来源 |
|---|---|---|---|---|
| CONSTRAINT-01 | PK | 全部表主键 | 每表 `id BIGINT UNSIGNED AUTO_INCREMENT` | 归纳 |
| CONSTRAINT-02 | FK | fk_batch_source | import_batch.source_id → data_source.id | REQ-01 |
| CONSTRAINT-03 | FK | fk_enterprise_source | enterprise.source_id → data_source.id | INV-01 |
| CONSTRAINT-04 | FK | fk_job_enterprise | job.enterprise_id → enterprise.id | REL-01 |
| CONSTRAINT-05 | FK | fk_posting_job | job_posting.job_id → job.id | REL-02 |
| CONSTRAINT-06 | FK | fk_job_skill | job_skill.job_id / skill_id / posting_id | REL-03、REL-04 |
| CONSTRAINT-07 | FK | fk_record_version_batch | record_version.batch_id → import_batch.id | REL-07 |
| CONSTRAINT-08 | FK | fk_stat_result_snapshot | stat_result.snapshot_id → stat_snapshot.id | REL-12 |
| CONSTRAINT-09 | FK | fk_forecast_snapshot_model | forecast_snapshot.model_id → forecast_model.id | REL-13 |
| CONSTRAINT-10 | FK | fk_forecast_result_snapshot | forecast_result.snapshot_id → forecast_snapshot.id | REL-15 |
| CONSTRAINT-11 | FK | fk_proposal_evidence | proposal_evidence.proposal_id → adjustment_proposal.id | REL-23 |
| CONSTRAINT-12 | FK | fk_user_role | sys_user_role.user_id / role_id | REL-26 |
| CONSTRAINT-13 | FK | fk_role_perm | sys_role_permission.role_id / perm_id | REL-27 |
| CONSTRAINT-14 | UNIQUE | uk_source_code | data_source.source_code | REQ-01 |
| CONSTRAINT-15 | UNIQUE | uk_batch_no | import_batch.batch_no | REQ-01 |
| CONSTRAINT-16 | UNIQUE | uk_posting_source_ext | job_posting(source_id, external_id) | REQ-02 |
| CONSTRAINT-17 | UNIQUE | uk_skill_name | skill.skill_name | REQ-05 |
| CONSTRAINT-18 | UNIQUE | uk_job_skill | job_skill(job_id, skill_id, posting_id) | REQ-04 |
| CONSTRAINT-19 | UNIQUE | uk_record_version | record_version(entity_type, entity_id, version_no) | INV-06 |
| CONSTRAINT-20 | UNIQUE | uk_stat_result | stat_result(snapshot_id, entity_type, entity_id, region_code, period) | REQ-06 |
| CONSTRAINT-21 | UNIQUE | uk_forecast_result | forecast_result(snapshot_id, entity_type, entity_id, region_code, forecast_year) | REQ-07 |
| CONSTRAINT-22 | CHECK | ck_salary_range | salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max | 指标 2 |
| CONSTRAINT-23 | CHECK | ck_experience_range | experience_min IS NULL OR experience_max IS NULL OR experience_min <= experience_max | 指标 2 |
| CONSTRAINT-24 | CHECK | ck_forecast_interval | value IS NULL OR (lower_bound <= value AND value <= upper_bound) | AC-13 |
| CONSTRAINT-25 | CHECK | ck_forecast_years | horizon_years BETWEEN 1 AND 2 | ASM-04 |
| CONSTRAINT-26 | CHECK | ck_confidence | confidence IS NULL OR (confidence >= 0 AND confidence <= 1) | INV-04 |
| CONSTRAINT-27 | CHECK | ck_headcount | headcount IS NULL OR headcount >= 1 | 指标 2 |
| CONSTRAINT-28 | TRIGGER | trg_audit_log_no_update | `audit_log` BEFORE UPDATE/DELETE → SIGNAL SQLSTATE '45000' | INV-02、AC-20 |
| CONSTRAINT-29 | TRIGGER | trg_record_version_immutable | `record_version` BEFORE UPDATE/DELETE → SIGNAL（版本快照不可改） | INV-06、AC-06 |
| CONSTRAINT-30 | UNIQUE | uk_review_no | review_request.review_no | INV-10 |
| CONSTRAINT-31 | FK | fk_review_requested_by | review_request.requested_by → sys_user.id | INV-10 |
| CONSTRAINT-32 | FK | fk_review_reviewed_by | review_request.reviewed_by → sys_user.id | INV-10 |
| CONSTRAINT-33 | CHECK | ck_review_not_self | reviewed_by IS NULL OR reviewed_by <> requested_by | INV-10、AC-25 |
| CONSTRAINT-34 | UNIQUE | uk_posting_dedupe | job_posting.dedupe_key | INV-08、AC-27 |
| CONSTRAINT-35 | CHECK | ck_publish_year | publish_year IS NULL OR publish_year BETWEEN 2000 AND 2100 | 指标 2 |
| CONSTRAINT-36 | UNIQUE | uk_region_city | region_dict.city_name | 指标 2 |

**主键与引用**：全部表使用自增主键；外键在同一 schema 内全部启用，跨 schema 一律逻辑引用（见 §4.1）。

**业务规则约束（业务不变量 → 可执行约束）**

| 不变量 | 约束表达 | 编号 |
|---|---|---|
| INV-01 来源可追溯 | `source_id`、`batch_id`、`imported_at`、`imported_by` 在正式数据表 NOT NULL；`record_version` 记录变更 | 约束 03/07 |
| INV-02 日志只读 | 应用账号无 UPDATE/DELETE 权限 + 触发器 SIGNAL；审计访问本身写日志 | CONSTRAINT-28 |
| INV-03 预测可复算 | `forecast_result.snapshot_id` NOT NULL；快照含物理序列与 `snapshot_hash` | 约束 10、INDEX-26 |
| INV-04 AI 分级 | `field_risk='KEY'` 且 `review_status='PENDING'` 时 `stat_eligible=0`（生成列） | FIELD-111、CONSTRAINT-26 |
| INV-05 建议可溯 | `proposal_evidence` 至少一条（应用层强制），引用统计/预测/版本 | 约束 11、REL-23 |
| INV-06 版本留存 | 更新走 `record_version`，删除改 `data_status`，物理删除禁止（触发器保护快照） | CONSTRAINT-19/29 |
| INV-07 来源授权 | `data_source.authorized=1` 才可建批次；批次拒绝留痕 | 约束 02、FIELD-005 |
| INV-08 导入幂等 | `import_batch(source_id, file_hash)` 逻辑唯一，重复提交返回既有批次；`job_posting.dedupe_key` 唯一（应用层校验 + 巡检） | INDEX-02、FIELD-018、CONSTRAINT-34 |
| INV-09 隔离不统计 | 统计与预测输入只取 `status/record_status` 有效且未隔离的记录；隔离数量在口径说明中披露 | FIELD-023、FIELD-111 |
| INV-10 覆盖双人复核 | 覆盖批次必须绑定 `review_request(status='APPROVED')` 才可 `APPLIED`；发起人≠复核人 | 约束 30–33、REL-30 |

**外键策略声明**：同一 schema 内全量使用外键与唯一约束；跨 schema 与多态引用不使用外键并说明替代机制：

- `record_version.entity_id` 为多态引用（指向多张表），无法建外键；替代机制：写入由应用服务统一负责，且 `record_version` 只增不改（触发器保护），定期巡检「实体不存在」的孤儿版本。
- `audit_log.user_id` 在用户被停用后仍需保留；引用仍建 FK 并设 `ON DELETE RESTRICT`（用户不物理删除）。

## 8. 数据字典

| 字段编号 | 字段名 | 类型 | 取值范围 / 枚举 | 格式规范 | 所属表 |
|---|---|---|---|---|---|
| FIELD-004 | source_type | ENUM | GOV_STAT / PLATFORM_PUBLIC / INDUSTRY_REPORT / SCHOOL_COOP / PURCHASED / MANUAL | — | data_source |
| FIELD-011 | update_freq | ENUM | DAILY / WEEKLY / MONTHLY / QUARTERLY / YEARLY / MANUAL | — | data_source |
| FIELD-012 | status | ENUM | ACTIVE / SUSPENDED / RETIRED | — | data_source |
| FIELD-016 | import_mode | ENUM | COLLECTOR / TEMPLATE / API / MANUAL | — | import_batch |
| FIELD-023 | status | ENUM | PENDING / VALIDATING / IMPORTED / PARTIAL / REJECTED / ROLLED_BACK | — | import_batch |
| FIELD-030 | region_province | VARCHAR(20) | 江苏 / 浙江 / 上海 / 安徽 | 省级行政区名 | enterprise、job、job_posting |
| FIELD-033 | scale | ENUM | MICRO / SMALL / MEDIUM / LARGE / UNKNOWN | — | enterprise |
| FIELD-039 | data_status | ENUM | ACTIVE / PENDING_COMPLETE / MERGED / DELETED | — | enterprise、job |
| FIELD-065 | education | ENUM | UNLIMITED / COLLEGE / BACHELOR / MASTER / DOCTOR | — | job_posting |
| FIELD-071 | headcount | SMALLINT UNSIGNED | ≥1 | 人 | job_posting |
| FIELD-075 | status | ENUM | ACTIVE / CLOSED / EXPIRED | — | job_posting |
| FIELD-081 | skill_type | ENUM | TECH / TOOL / ENGINEERING / DOMAIN / GENERAL | — | skill |
| FIELD-084 | status | ENUM | PENDING / ACTIVE / MERGED / DISABLED | — | skill |
| FIELD-094 | alias_type | ENUM | SYNONYM / ABBR / TYPO / EN / ZH | — | skill_alias |
| FIELD-102 | requirement_level | ENUM | MUST / NICE / MENTION | — | job_skill |
| FIELD-105 | field_risk | ENUM | KEY / LOW | — | job_skill、extract_result |
| FIELD-106 | review_status | ENUM | PENDING / APPROVED / REJECTED / AUTO_APPROVED | — | job_skill、extract_result |
| FIELD-114 | entity_type | ENUM | ENTERPRISE / JOB / POSTING / SKILL / COURSE / KNOWLEDGE_POINT / CASE_RESOURCE / PROPOSAL | — | record_version |
| FIELD-119 | change_type | ENUM | CREATE / UPDATE / MERGE / DELETE | — | record_version |
| FIELD-127 | issue_type | ENUM | MISSING / DUPLICATE / OUTLIER / CONFLICT / STALE / UNVERIFIABLE_SOURCE | — | quality_issue |
| FIELD-131 | status | ENUM | OPEN / PROCESSING / RESOLVED / IGNORED | — | quality_issue |
| FIELD-137 | task_type | ENUM | SKILL_EXTRACT / TAG_MERGE / STAT_BUILD / FORECAST / REPORT | — | extract_task |
| FIELD-140 | status | ENUM | QUEUED / RUNNING / SUCCEEDED / FAILED / CANCELLED | — | extract_task |
| FIELD-164 | metric_code | ENUM | JOB_HEAT / SKILL_HEAT / SKILL_TREND / SKILL_ASSOC / COURSE_COVERAGE | — | stat_snapshot |
| FIELD-170 | status | ENUM | BUILDING / READY / FAILED / SUPERSEDED | — | stat_snapshot |
| FIELD-190 | status | ENUM | TRAINING / ACTIVE / RETIRED / FAILED | — | forecast_model |
| FIELD-204 | status | ENUM | BUILT / FROZEN | — | forecast_snapshot |
| FIELD-226 | status | ENUM | DRAFT / PUBLISHED / INVALID | — | forecast_result |
| FIELD-233 | alert_type | ENUM | SKILL_SURGE / SKILL_DECLINE / JOB_DEMAND_RISE / JOB_DEMAND_FALL / DATA_GAP / MODEL_DRIFT | — | alert |
| FIELD-243 | status | ENUM | OPEN / ACKED / CLOSED / FALSE_POSITIVE | — | alert |
| FIELD-272 | kp_type | ENUM | KNOWLEDGE / SKILL / TOOL / ENGINEERING | — | knowledge_point |
| FIELD-273 | stage | ENUM | REQUIREMENT / DESIGN / CODING / TESTING / DEPLOY / MAINTENANCE | — | knowledge_point |
| FIELD-295 | stage | ENUM | REQUIREMENT / DESIGN / CODING / TESTING / DEPLOY / MAINTENANCE / FULL | — | case_resource |
| FIELD-302 | status | ENUM | DRAFT / PUBLISHED / DISABLED | — | case_resource |
| FIELD-314 | proposal_type | ENUM | ADD_COURSE / REMOVE_COURSE / ADJUST_CONTENT / ADD_PROJECT / ADJUST_DIRECTION | — | adjustment_proposal |
| FIELD-321 | review_status | ENUM | DRAFT / SUBMITTED / APPROVED / REJECTED / OBSERVED | — | adjustment_proposal |
| FIELD-338 | decision | ENUM | APPROVE / REJECT / OBSERVE | — | proposal_review |
| FIELD-349 | status | ENUM | PLANNED / IN_PROGRESS / DONE / CANCELLED | — | project_item |
| FIELD-359 | status | ENUM | ACTIVE / LOCKED / DISABLED | — | sys_user |
| FIELD-367 | role_type | ENUM | SYSTEM_ADMIN / SAFETY_ADMIN / AUDITOR / MAJOR_LEAD / TEACHER / ANALYST | — | sys_role |
| FIELD-392 | event_type | ENUM | LOGIN / LOGOUT / LOGIN_FAIL / LOGIN_LOCKED / DATA_IMPORT / DATA_EXPORT / AI_EXTRACT / AI_REVIEW / FORECAST_PUBLISH / PROPOSAL_SUBMIT / PROPOSAL_REVIEW / PERM_GRANT / PERM_REVOKE / AUDIT_REPORT_EXPORT / OTHER | — | audit_log |
| FIELD-395 | result | ENUM | SUCCESS / DENIED / FAILED | — | audit_log |

**枚举集中定义**

| 枚举名 | 取值 | 含义 |
|---|---|---|
| region_province | 江苏、浙江、上海、安徽 | 长三角四地（ASM-02） |
| data_status | ACTIVE、PENDING_COMPLETE、MERGED、DELETED | 当前有效 / 待补全 / 已合并 / 逻辑删除 |
| review_status（抽取） | PENDING、APPROVED、REJECTED、AUTO_APPROVED | 待复核 / 通过 / 驳回 / 低风险自动生效 |
| evidence_status | SUFFICIENT、INSUFFICIENT | 依据充分 / 依据不足（降级观察项） |
| project_stage | REQUIREMENT…MAINTENANCE | 软件工程六环节 |

| FIELD-401 | id | BIGINT UNSIGNED | — | PK | review_request |
| FIELD-402 | review_no | VARCHAR(40) | — | 单号 | review_request |
| FIELD-403 | review_type | ENUM | OVERWRITE_IMPORT / PERM_CHANGE | — | review_request |
| FIELD-404 | object_type | VARCHAR(32) | — | 对象类型 | review_request |
| FIELD-405 | object_id | VARCHAR(64) | — | 对象标识 | review_request |
| FIELD-406 | requested_by | BIGINT UNSIGNED | — | FK sys_user | review_request |
| FIELD-407 | reviewed_by | BIGINT UNSIGNED | — | FK sys_user（可空） | review_request |
| FIELD-408 | status | ENUM | PENDING / APPROVED / REJECTED / APPLIED | — | review_request |
| FIELD-409 | reason | VARCHAR(255) | — | 结论说明 | review_request |
| FIELD-410 | created_at | DATETIME(3) | — | 发起时间 | review_request |
| FIELD-411 | reviewed_at | DATETIME(3) | — | 复核时间 | review_request |
| FIELD-412 | name_norm | VARCHAR(200) | — | 企业归一 | enterprise |
| FIELD-413 | education_raw | VARCHAR(32) | 原文 | — | job_posting |
| FIELD-414 | experience_raw | VARCHAR(32) | 原文 | — | job_posting |
| FIELD-415 | posting_type | ENUM | FULL_TIME / INTERNSHIP / PART_TIME / CAMPUS / OTHER | — | job_posting |
| FIELD-416 | job_category | VARCHAR(64) | 来源分类 | — | job_posting |
| FIELD-417 | publish_year | SMALLINT UNSIGNED | 2000–2100 | 年 | job_posting |
| FIELD-418 | dedupe_key | CHAR(32) | MD5 十六进制 | — | job_posting |
| FIELD-419 | import_row_no | INT UNSIGNED | ≥1 | 行号 | job_posting |
| FIELD-420 | id | BIGINT UNSIGNED | — | PK | region_dict |
| FIELD-421 | city_name | VARCHAR(20) | 唯一 | — | region_dict |
| FIELD-422 | province_name | VARCHAR(20) | 江苏 / 浙江 / 上海 / 安徽 / 其他 | — | region_dict |
| FIELD-423 | city_code | VARCHAR(12) | 行政区划代码 | — | region_dict |
| FIELD-424 | created_at | DATETIME(3) | — | 创建时间 | region_dict |
| FIELD-433 | prompt_version | VARCHAR(40) | 版本号 | 默认 'job-skill-extract@1.0.0' | extract_result |
| FIELD-434 | input_hash | CHAR(64) | SHA-256 十六进制 | NULL | extract_result |

## 9. 非功能需求

- **性能**：按首期 13,464 条（智联招聘 2024 样本）、年增量 ≤ 20,000 条设计；核心查询（区域+时间聚合、岗位下钻、复核队列）P95 < 500ms 为设计目标，作为**假设**，实测口径待确认（TBD-03）。
- **扩展性**：区域维度以字典表/枚举扩展；年份增长后 `job_posting`、`audit_log` 按年分表/分区；统计与预测为读多写少，可加汇总表（暂未物化，见 TBD-03）。
- **安全性**：口令只存散列（bcrypt/Argon2，具体算法待确认）；手机号展示掩码；审计日志只读；导出审计报表本身写日志（AC-22）。
- **一致性**：单库事务保证批次内原子性；跨 AI 服务的异步任务以状态机 + 失败重试保证最终一致，失败不产生半成品（SCN-01 异常场景）。
- **可维护性**：快照与版本表只增不改；统计口径变更以 `previous_snapshot_id` 串联。

## 10. 数据生命周期管理

- **保留**：全量保留、不物理删除（用户确认）；`record_version`、`audit_log` 永久保留。
- **逻辑删除**：业务表用 `data_status='DELETED'` 标记；技能用 `status='DISABLED'`；文件资源用 `status='DISABLED'`。物理删除仅限草稿态且无引用时，由运维脚本在审批后执行（待确认）。
- **归档**：`audit_log` 按年分表（已确认）；`job_posting` 超 5 年转历史表（待确认，TBD-03）。
- **备份与恢复边界**：需求方要求可追溯与可导出；RPO/RTO、备份频率与保留期未确认（TBD-03），本文不展开运维方案。

## 11. 外部依赖与集成

| 外部系统 | 交互数据 | 方向 | 同步方式 | 一致性要求 |
|---|---|---|---|---|
| 大模型 API 网关 | 岗位文本、抽取候选、预测说明、报告草稿 | 双向 | 异步任务（`extract_task`） | 最终一致；失败可重试，不落错误数据 |
| 数据源采集器 | 企业/岗位/招聘原始数据 | 入 | 定时/增量，落 `import_batch` | 批次原子性；未授权来源整批拒绝 |
| 报表导出服务 | 审计报表、分析报告（Word/PDF/Excel） | 出 | 同步生成 + 记录导出事件 | 内容与日志一致（AC-22） |
| Redis | 会话、热点缓存 | 双向 | 同步 | 非真相源，可丢 |
| 校内教务/就业系统 | 课程、专业、就业数据 | 待定 | 待定（TBD-03） | 未确认，不建模 |
| 向量库 | 语义检索（按场景接入） | 待定 | 待定（TBD-04） | 未确认，不建模 |

## 12. 风险、假设与待确认项

| 编号 | 类型 | 描述 | 影响 | 建议处理 |
|---|---|---|---|---|
| DBR-01 | 风险 | 数据源合规未落地（RSK-01）时，`data_source.authorized` 长期为 0，D1 无数据 | 系统空转 | 先完成来源清单与授权登记 |
| DBR-02 | 风险 | `record_version` 全量快照带来存储增长 | 存储成本 | 按年归档/压缩（待确认） |
| DBR-03 | 风险 | 审计日志按年分表后跨年查询变复杂 | 审计报表性能 | 建统一视图 `v_audit_log` |
| DBR-04 | 风险 | 抽取结果与技能要求两份表存在状态漂移 | 统计口径不一致 | 以 `job_skill` 为唯一统计源，`extract_result` 仅候选 |
| DBA-01 | 假设 | 首期 13,464 条（2024 智联样本）、年增量 ≤ 20,000 条，单表+归档足够 | 分区设计 | 超出时改为按年分区 |
| DBA-02 | 假设 | 统计结果采用快照表存储而非实时计算 | 查询性能 | 数据量增大后评估物化 |
| DBT-01 | 待确认 | 关键字段/低风险字段清单（TBD-05） | `field_risk` 取值与复核流程 | 由数据分析员确认 |
| DBT-02 | 待确认 | 全文检索与向量库是否首版启用（TBD-04） | 是否加 FULLTEXT/向量表 | 首版可只做结构化检索 |
| DBT-03 | 待确认 | 历史数据与日志的归档期限、RPO/RTO | 生命周期与备份 | 运维与审计确认 |
| DBT-04 | 待确认 | 建议评审人是谁（TBD-02） | `proposal_review.reviewer_id` 的校验规则 | 业务方确认 |
| DBT-05 | 待确认 | 统计口径的具体指标定义（热度如何计算） | `stat_result.metric_value` 语义 | 与数据分析员确认 |
| DBT-06 | 待确认 | 数据集中「工作区域、招聘人数、公司地点、工作地点、招聘结束日期」6 列全空 | 区域下钻、在招状态与人数统计缺失 | 空值入库并计入质量台账；补采或人工补录后再修口径 |

## 13. 追溯关系矩阵

### 13.1 ENTITY → REQ

| 实体 | 关联需求 |
|---|---|
| ENTITY-01 数据来源 | REQ-01、INV-07 |
| ENTITY-02 导入批次 | REQ-01、REQ-03 |
| ENTITY-03 企业 | REQ-01、REQ-02 |
| ENTITY-04 岗位 | REQ-01、REQ-02、REQ-04 |
| ENTITY-05 招聘需求 | REQ-01、REQ-02 |
| ENTITY-06 技能 | REQ-05 |
| ENTITY-07 技能同义映射 | REQ-05、AC-11 |
| ENTITY-08 岗位—技能要求 | REQ-04、REQ-05、INV-04 |
| ENTITY-09 记录版本 | REQ-03、INV-06 |
| ENTITY-10 数据质量问题 | REQ-02 |
| ENTITY-11 AI 抽取任务 | REQ-04 |
| ENTITY-12 抽取结果 | REQ-04 |
| ENTITY-13 统计快照 | REQ-06 |
| ENTITY-14 统计结果 | REQ-06、REQ-08 |
| ENTITY-15 预测模型版本 | REQ-07、REQ-09 |
| ENTITY-16 预测输入快照 | REQ-07、INV-03 |
| ENTITY-17 预测输入序列 | INV-03、AC-16 |
| ENTITY-18 预测结果 | REQ-07、REQ-08 |
| ENTITY-19 预警 | REQ-08 |
| ENTITY-20 模型评估 | REQ-09 |
| ENTITY-21 课程 | REQ-10 |
| ENTITY-22 知识技能点 | REQ-10 |
| ENTITY-23 课程—知识点 | REQ-10 |
| ENTITY-24 技能—知识点 | REQ-10 |
| ENTITY-25 案例资源 | REQ-12 |
| ENTITY-26 案例资源—知识点 | REQ-12 |
| ENTITY-27 专业调整建议 | REQ-11 |
| ENTITY-28 建议依据 | REQ-11、INV-05 |
| ENTITY-29 建议评审 | REQ-11 |
| ENTITY-30 配套项目清单 | REQ-11 |
| ENTITY-31 用户 | REQ-14 |
| ENTITY-32 角色 | REQ-14 |
| ENTITY-33 权限 | REQ-14 |
| ENTITY-34 用户角色 | REQ-14 |
| ENTITY-35 角色权限 | REQ-14 |
| ENTITY-36 审计日志 | REQ-13、REQ-15、INV-02 |
| ENTITY-37 复核单 | INV-10、AC-25 |
| ENTITY-38 区域字典 | 指标 2、AC-12 |
| ENTITY-39 覆盖导入暂存 | INV-10、AC-25 |

### 13.2 REL → REQ

| 关系 | 关联需求 |
|---|---|
| REL-01 企业→岗位 | REQ-01 |
| REL-02 岗位→招聘需求 | REQ-01、REQ-02 |
| REL-03 岗位→岗位—技能要求 | REQ-04 |
| REL-04 技能→岗位—技能要求 | REQ-04、REQ-05 |
| REL-05 技能→同义映射 | REQ-05 |
| REL-06 来源→批次 | REQ-01、INV-07 |
| REL-07 批次→记录版本 | REQ-03 |
| REL-08 记录版本→实体（多态） | INV-06 |
| REL-09 批次→质量问题 | REQ-02 |
| REL-10 任务→抽取结果 | REQ-04 |
| REL-11 技能→抽取结果 | REQ-05 |
| REL-12 统计快照→统计结果 | REQ-06 |
| REL-13 模型→输入快照 | REQ-07 |
| REL-14 快照→输入序列 | INV-03 |
| REL-15 快照→预测结果 | REQ-07 |
| REL-16 模型→评估 | REQ-09 |
| REL-17 预测结果→预警 | REQ-08 |
| REL-18 课程→课程知识点 | REQ-10 |
| REL-19 知识点→课程知识点 | REQ-10 |
| REL-20 知识点→技能知识点 | REQ-10 |
| REL-21 技能→技能知识点 | REQ-10 |
| REL-22 资源→资源知识点 | REQ-12 |
| REL-23 建议→依据 | REQ-11、INV-05 |
| REL-24 建议→评审 | REQ-11 |
| REL-25 建议→项目 | REQ-11 |
| REL-26 用户↔角色 | REQ-14 |
| REL-27 角色↔权限 | REQ-14 |
| REL-28 用户→审计日志 | REQ-13 |
| REL-29 技能→技能（合并） | REQ-05 |
| REL-30 批次→复核单 | INV-10、AC-25 |
| REL-31 用户→复核单 | INV-10、AC-25 |
| REL-32/33 批次/需求→覆盖暂存 | INV-10、AC-25 |

### 13.3 TABLE → REQ

| 逻辑结构 | 关联需求 |
|---|---|
| TABLE-01 data_source | REQ-01、INV-07 |
| TABLE-02 import_batch | REQ-01、REQ-03 |
| TABLE-03 enterprise | REQ-01、REQ-02 |
| TABLE-04 job | REQ-01、REQ-02、REQ-04 |
| TABLE-05 job_posting | REQ-01、REQ-02 |
| TABLE-06 skill | REQ-05 |
| TABLE-07 skill_alias | REQ-05 |
| TABLE-08 job_skill | REQ-04、INV-04 |
| TABLE-09 record_version | REQ-03、INV-06 |
| TABLE-10 quality_issue | REQ-02 |
| TABLE-11 extract_task | REQ-04 |
| TABLE-12 extract_result | REQ-04 |
| TABLE-13 stat_snapshot | REQ-06 |
| TABLE-14 stat_result | REQ-06 |
| TABLE-15 forecast_model | REQ-07、REQ-09 |
| TABLE-16 forecast_snapshot | REQ-07、INV-03 |
| TABLE-17 forecast_input_series | INV-03 |
| TABLE-18 forecast_result | REQ-07、REQ-08 |
| TABLE-19 alert | REQ-08 |
| TABLE-20 forecast_eval | REQ-09 |
| TABLE-21 course | REQ-10 |
| TABLE-22 knowledge_point | REQ-10 |
| TABLE-23 course_kp | REQ-10 |
| TABLE-24 skill_kp | REQ-10 |
| TABLE-25 case_resource | REQ-12 |
| TABLE-26 case_resource_kp | REQ-12 |
| TABLE-27 adjustment_proposal | REQ-11 |
| TABLE-28 proposal_evidence | REQ-11、INV-05 |
| TABLE-29 proposal_review | REQ-11 |
| TABLE-30 project_item | REQ-11 |
| TABLE-31 sys_user | REQ-14 |
| TABLE-32 sys_role | REQ-14 |
| TABLE-33 sys_permission | REQ-14 |
| TABLE-34 sys_user_role | REQ-14 |
| TABLE-35 sys_role_permission | REQ-14 |
| TABLE-36 audit_log | REQ-13、REQ-15、INV-02 |
| TABLE-37 review_request | INV-10、AC-25 |
| TABLE-38 region_dict | 指标 2、AC-12、AC-27 |
| TABLE-39 import_overwrite_staging | INV-10、AC-25 |

### 13.4 FIELD / CONSTRAINT / INDEX → REQ | 归纳 | 假设 | 待确认

| 设计项 | 来源 |
|---|---|
| TABLE-01/02/03/04/05 全部字段 | REQ-01、REQ-02、REQ-03、INV-01（归纳补充区域、质量评分） |
| FIELD-104～111（复核、置信度、字段风险） | REQ-04、INV-04、TBD-05 |
| FIELD-113～122（版本快照） | INV-06、AC-03、AC-06 |
| FIELD-162～182（统计口径与结果） | REQ-06、AC-12（指标定义待确认 DBT-05） |
| FIELD-183～257（模型、快照、结果、预警、评估） | REQ-07、REQ-08、REQ-09、INV-03 |
| FIELD-258～310（课程、知识点、资源） | REQ-10、REQ-12、D4 |
| FIELD-311～351（建议、依据、评审、项目） | REQ-11、INV-05 |
| FIELD-352～387（用户、角色、权限） | REQ-14、任务书表 7-7 |
| FIELD-388～400（审计日志） | REQ-13、REQ-15、INV-02 |
| FIELD-401～411（复核单） | INV-10、AC-25 |
| FIELD-412～424（数据集适配字段与区域字典） | 智联招聘 2024 数据集、指标 2、INV-08 |
| FIELD-433～434（提示词版本与输入指纹） | AC-26、INV-04 |
| FIELD-425～432（覆盖暂存） | INV-10、AC-25、INV-01 |
| CONSTRAINT-34～36（幂等键、发布年份、城市唯一） | INV-08、AC-27、指标 2 |
| INDEX-41～44（幂等、年度区域、类别趋势、城市） | INV-08、AC-12、指标 2 |
| CONSTRAINT-02～13（外键） | 归纳（引用完整性默认策略） |
| CONSTRAINT-22～27（业务校验） | 指标 2、AC-13、INV-04 |
| CONSTRAINT-28/29（触发器） | INV-02、INV-06 |
| CONSTRAINT-30～33（复核单） | INV-10、AC-25 |
| INDEX-01～37 | 归纳（依据已确认查询路径） |
| INDEX-38（全文索引） | 待确认（TBD-04） |
| INDEX-39/40（复核单） | INV-10、AC-25 |

### 13.5 ENTITY / REL → 风险 / 假设 / 待确认项

| 设计项 | 关联条目 |
|---|---|
| ENTITY-01 数据来源 | DBR-01、RSK-01、TBD-01 |
| ENTITY-06/07 技能与别名 | DBR-04、DBT-01 |
| ENTITY-08 岗位—技能要求 | DBT-01、RSK-03 |
| ENTITY-09 记录版本 | DBR-02、TBD-03 |
| ENTITY-13/14 统计快照与结果 | DBT-05、DBA-02 |
| ENTITY-16/17/18 预测快照与结果 | RSK-04、DBT-03 |
| ENTITY-27/29 建议与评审 | DBT-04、RSK-05 |
| ENTITY-36 审计日志 | DBR-03、TBD-03 |
| ENTITY-37 复核单 | DBT-04（复核人未定） |
| REL-08 多态引用 | 无外键风险（§7 已说明） |
| REL-17 预测→预警 | DBT-05（阈值未定） |
| ENTITY-38 区域字典 | DBT-06（城市映射与缺失列） |

## 提交前自检

- [x] 数据库类型、引擎/方言、版本三项明确：MySQL 8.0、InnoDB、关系型（任务书表 7-4）。
- [x] 每个 ENTITY 可追溯到 REQ 或标为归纳/假设/待确认（§13.1）。
- [x] 每个 REL 有基数与可空性（§5.3）。
- [x] 每张表每个字段有来源标注。
- [x] 外键策略已声明；多态引用与日志用户引用两处例外已说明替代机制与风险。
- [x] 每个 INDEX 有创建依据；全文索引标 `待确认`。
- [x] 业务不变量 10 条均有约束映射（§7），含复核双人规则。
- [x] 数据字典覆盖全部枚举与关键字段。
- [x] 生命周期写清保留/归档/删除，未滑入运维实施。
- [x] 五组追溯矩阵完整（§13.1～13.5）。
- [x] 全文无 ORM 配置、建表 SQL、迁移脚本或持久层代码。
- [x] 未确认信息均标 `待确认` / `假设`。