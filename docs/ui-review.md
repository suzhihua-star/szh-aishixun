# UI 审查与优化记录（S003-2 · 代码模式）

- 日期：2026-12-08
- 范围：`frontend/src` 全部真实路由（19 条，含 403/404）
- 事实源：代码与路由（`frontend/src/router/index.ts`）

## 1. 覆盖清单（19/19 已截图审查）

| 路由 | 页面 | 结论 |
|---|---|---|
| `/` | 总览看板 | 保留（本轮仅统一顶栏） |
| `/login` | 登录 | 保留 |
| `/sources` | 数据来源 | 保留 |
| `/imports` | 导入管理 | 重做（dropzone、字段说明、批次历史） |
| `/imports/:id` | 导入批次详情 | 保留 |
| `/masterdata` | 主数据 | 保留（上一次已修查看滚动） |
| `/masterdata/:id` | 岗位详情 | 保留 |
| `/reviews` | 待复核 | 保留 |
| `/skills` | 技能复核 | 空态改用 `EmptyState` |
| `/analysis` | 热度与关联分析 | 空态改用 `EmptyState` |
| `/forecast` | 人才需求预测 | 空态改用 `EmptyState` |
| `/alerts` | 预警清单 | 保留（空表可后续加空态） |
| `/courses` | 课程覆盖 | 保留 |
| `/cases` | 案例资源 | 保留 |
| `/proposals` | 年度建议 | 保留 |
| `/proposals/:id` | 建议详情 | 保留 |
| `/audit` | 审计日志 | 保留 |
| `/system/users` | 用户与角色 | 保留 |
| `/403`、`/404` | 状态页 | 保留 |

## 2. 审查发现（按影响排序）

1. **标题重复**：`MainLayout` 顶栏与页内 `h1` 显示同一标题（“主数据”“导入管理”各出现两次），首屏层级冗余。
2. **空态单薄**：分析、预测、技能复核只有一行灰字，大面积留白，缺少“下一步做什么”。
3. **导入页可用性**：原生 `<input type=file>` 无拖拽、无字段说明、无批次历史，与“可回溯”的产品语气不匹配。
4. **表格可读性**：批次号/日期换行，数字列未右对齐；行内操作链接过多且间距不足。
5. **可访问性基线缺失**：无统一 `:focus-visible` 焦点环、未尊重 `prefers-reduced-motion`；表单标签部分依赖 placeholder。
6. **样式注释乱码**：`styles.css` 第 889 行 T057 段注释为 GBK 乱码字节（不影响运行，影响维护）。

## 3. 本轮已实施

- 顶栏改为面包屑「工作台 / 当前页」，移除与页内 `h1` 重复的大标题（`layouts/MainLayout.vue`）。
- 新增 `components/EmptyState.vue`（图标 + 标题 + 说明 + 可选操作，支持 `compact`），替换分析、预测、技能复核三处空态。
- 重写导入页（`views/ImportListView.vue`）：
  - 自定义 dropzone（拖拽/点击、隐藏原生 input、50 MB 校验、文件 chip）；
  - 字段说明表（智联 19 列表头含义与必填）；
  - 最近批次表（状态徽章、行数/成功数、查看入口），`stores/import.ts` 新增 `loadHistory()`；
  - 模板下载、清空、随机文件指纹（配合 INV-08）。
- 设计令牌与状态样式（`styles.css`）：面包屑、`card-title`、dropzone、empty-state、badge 语义色、link-action、table-compact、`:focus-visible` 焦点环、`prefers-reduced-motion`；修复乱码注释。
- 回归修正：`.card label{display:block}` 覆盖 dropzone 的 flex，已用 `.card .dropzone{display:flex}` 修复；Vite 组件缓存导致的 `Failed to resolve component: EmptyState` 经重启 dev server 解决。

## 4. 未完成 / 建议

- `/alerts` 空表、`/cases` 空表仍可再套 `EmptyState`（下一轮统一）。
- 图表（热度矩阵、趋势线）目前用 SVG 手工绘制，建议后续接入 ECharts 以获得坐标轴/提示/导出能力。
- 可访问性仍需逐页核对：表单 label 与控件关联、Tab 顺序、对比度；建议在 `pnpm e2e` 中加 `@axe-core/playwright` 冒烟。
- 移动端（≤960px）仅侧栏折叠为横向导航，表格横向滚动未专门优化。

## 5. 验证证据

- `pnpm typecheck`：0 错误
- `pnpm test`：37 例通过
- `pnpm build`：通过
- `pnpm e2e`：2 条通过（主链路 T063、建议与审计 T064）
- 截图：`logs/ui-audit/*.png`（19 张，1440×900）
