# 教学案例资源库（docs/cases）

本目录存放与「产业数据库与人才需求预测系统」配套的教学案例，覆盖数据库、程序设计、软件测试与 AI 工程四类课程。案例不是脱离项目的练习题：每个案例都绑定项目里**真实的表、接口、约束与不变量**，学生做完后产出的代码/测试可以直接回填到项目仓库。

## 1. 案例清单

| 编码 | 标题 | 类型 | 主要课程 | 关联知识点 | 核心验收 | 建议学时 |
|---|---|---|---|---|---|---|
| [CASE-DATA-001](CASE-DATA-001-招聘数据清洗与归一.md) | 招聘数据清洗与归一 | CASE | SE101 程序设计基础 | KP-01、KP-02 | AC-27、AC-03、AC-04、AC-24 | 2+2 |
| [CASE-SQL-002](CASE-SQL-002-技能需求统计与索引调优.md) | 技能需求 Top-N 统计与执行计划调优 | CASE | SE201 数据库原理 | KP-03、KP-04 | AC-12、AC-10 | 2+2 |
| [CASE-TX-003](CASE-TX-003-批次导入幂等与事务边界.md) | 批次导入的幂等设计与事务边界 | PROJECT | SE201 / 综合实践 | KP-03、KP-05 | AC-23、AC-01、AC-25 | 2 周 |
| [CASE-TEST-004](CASE-TEST-004-幂等与并发导入测试设计.md) | 为幂等与并发写一套可重复的集成测试 | LAB | SE301 软件测试 | KP-05、KP-06 | AC-23、AC-24、AC-25 | 4 学时 |
| [CASE-AI-005](CASE-AI-005-AI抽取分级复核与审计.md) | AI 抽取的分级生效、人工复核与审计留痕 | PROJECT | SE301 / 综合实践 | KP-02、KP-06 | AC-07、AC-08、AC-09、AC-10 | 3 周 |

> 知识点与课程 ID 以 `curriculum_db` 种子数据为准（KP-01..06 对应 `knowledge_point.id` 1..6；课程 SE101/SE201/SE301 对应 `course.id` 1/2/3）。若你的库经过重建，请先用 `scripts/seed-cases.ps1 -DryRun` 确认映射存在。

## 2. 案例与项目机制的对应关系

```mermaid
flowchart LR
    A[CASE-DATA-001<br/>清洗与归一] --> B[原始招聘数据]
    B --> C[CASE-TX-003<br/>批次幂等与事务]
    C --> D[(job_posting / job_skill)]
    D --> E[CASE-SQL-002<br/>统计与索引]
    E --> F[看板与预测]
    C --> G[CASE-TEST-004<br/>集成测试]
    G --> C
    H[CASE-AI-005<br/>AI 分级复核] --> D
```

五个案例覆盖「采集 → 入库 → 统计 → AI 增强」的主链路，且有意让相邻案例共享同一份数据与同一组约束：

- 清洗案例决定「什么值可以入库」；
- 事务案例决定「重复/覆盖时入库是否安全」；
- 测试案例证明「安全不是靠人肉检查」；
- SQL 案例决定「统计口径是否可信」；
- AI 案例决定「机器生成的数据能否进入统计」。

## 3. 上传到系统

案例正文以 Markdown 文件形式上传到课程资源库，接口为 `POST /api/v1/cases`（curriculum-service，默认 `http://127.0.0.1:8084`）。

一键上传（需五个服务已启动）：

```powershell
# 预览将要上传的内容，不写库
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/seed-cases.ps1 -DryRun

# 正式上传（默认上传人 id=3，即种子数据中的张老师）
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/seed-cases.ps1

# 指定服务地址与上传人
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/seed-cases.ps1 -BaseUrl http://127.0.0.1:8084 -UploaderId 3
```

脚本行为：

- 读取本目录 5 个 `.md` 文件，按文件内 `案例编码` 上传；
- `resourceCode` 取「文件名前缀」，例如 `CASE-DATA-001`；
- `title` 取一级标题；
- `kpIds` 按第 1 节表格绑定；
- 同一 `resourceCode` + 相同内容重复上传时，服务端返回既有资源（幂等），脚本打印 `reused`；
- 内容变化时生成新版本（`versionNo + 1`）；旧文件仍留在存储目录（当前表只保存最新版本指针，版本历史查询尚未实现，这是后续「版本可查」的缺口）。

验证：

```powershell
# 按知识点查（例如 KP-05 事务与锁）
Invoke-RestMethod 'http://127.0.0.1:8084/api/v1/cases?kpId=5' | ConvertTo-Json -Depth 5

# 按课程查（SE201 数据库原理）
Invoke-RestMethod 'http://127.0.0.1:8084/api/v1/cases?courseId=2' | ConvertTo-Json -Depth 5
```

也可以在前端「案例资源」页面按课程/知识点筛选查看。

> 当前上传实现直接把资源置为 `PUBLISHED`（`CaseMapper.xml` 的 `insert` 语句固定写入 `status='PUBLISHED'`），没有独立的「草稿→发布」流程，也没有发布接口。列表接口不按状态过滤；若后续增加审核流，需要同时改服务与案例页面的可见性规则。

## 4. 批改与评分建议

| 维度 | 权重 | 说明 |
|---|---|---|
| 正确性 | 40% | 验收表中的硬性断言是否全部通过（数值、状态、行数） |
| 可追溯 | 20% | 测试名/提交信息是否引用 `AC-xx` / `INV-xx`；报告是否写明口径 |
| 证据 | 20% | 是否有执行计划、失败记录、前后对比等可复核证据 |
| 边界 | 10% | 空值、异常值、并发、重复提交是否覆盖 |
| 表达 | 10% | 报告能否让未参与的同学复现 |

不建议只按「代码能不能跑」评分：本项目的核心训练目标是**让结论可复核**，而不是让程序不报错。

## 5. 维护约定

- 案例正文中的表名、字段名、接口路径必须与代码一致；改代码时同步改案例，否则案例就是错误文档。
- 数字（13,464 行、13,380 条需求等）来自首期数据集；更换数据集时在案例顶部注明新口径。
- 新增案例请沿用 `CASE-<主题>-<序号>-<中文标题>.md` 命名，并更新第 1 节表格与 `scripts/seed-cases.ps1` 的映射。
- 案例中的「参考实现位置」只写路径，不复制大段源码，避免代码演进后文档失真。

## 6. 与项目文档的关系

- 需求与验收编号：`spec.md`（本目录只引用，不重新定义）；
- 表结构与索引：`db-design.md`；
- 架构与事务边界：`plan.md`；
- 提示词与模型版本：`docs/prompts/ai-business-prompts.md`；
- 发布门禁：`docs/release-checklist.md`。

案例是这些文档的**教学投影**：如果案例与 `spec.md` 冲突，以 `spec.md` 为准，并提 issue 修案例。
