import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import {
  buildAssociation,
  buildHeatRows,
  buildPostingTrend,
  buildTotalTrend,
  buildTrend,
  formatPeriod,
  periodsOf,
  useAnalysisStore
} from './analysis'
import type { StatSnapshotView, StatValueView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get, post } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)

const values: StatValueView[] = [
  { entityType: 'SKILL', entityId: 3, regionCode: '江苏/南京', period: '2024 Q1', metricValue: 10, rankNo: 1 },
  { entityType: 'SKILL', entityId: 3, regionCode: '江苏/南京', period: '2024 Q2', metricValue: 30, rankNo: 1 },
  { entityType: 'SKILL', entityId: 9, regionCode: '江苏/南京', period: '2024 Q1', metricValue: 5, rankNo: 2 },
  { entityType: 'JOB', entityId: 2, regionCode: '上海/上海', period: '2024 Q1', metricValue: 40, rankNo: 1 }
]

const snapshot: StatSnapshotView = {
  id: 7,
  snapshotNo: 'STAT-1',
  metricCode: 'SKILL_HEAT',
  status: 'READY',
  windowStart: '2024-01-01',
  windowEnd: '2024-06-30',
  sourceBatchIds: [11, 12],
  values
}

describe('analysis helpers', () => {
  it('热力图按合计降序，强度按全表最大值归一，缺失期补 0', () => {
    const periods = periodsOf(values)
    const rows = buildHeatRows(values, periods)

    expect(periods).toEqual(['2024 Q1', '2024 Q2'])
    expect(rows.map((row) => row.key)).toEqual(['JOB#2', 'SKILL#3', 'SKILL#9'])
    expect(rows[0].cells.map((cell) => cell.value)).toEqual([40, 0])
    expect(rows[0].cells[0].intensity).toBe(1)
    expect(rows[1].cells.map((cell) => cell.intensity)).toEqual([0.25, 0.75])
  })

  it('对象标签优先使用后端返回的技能名/岗位名', () => {
    const named: StatValueView[] = [
      { ...values[0], entityName: 'Java' },
      { ...values[1], entityName: 'Java' }
    ]
    expect(buildHeatRows(named, periodsOf(named))[0].label).toBe('Java')
  })

  it('趋势线只取指定对象并按时间期排序', () => {
    expect(buildTrend(values, 'SKILL#3')).toEqual([
      { period: '2024 Q1', value: 10 },
      { period: '2024 Q2', value: 30 }
    ])
    expect(buildTrend(values, 'MISSING#1')).toEqual([])
  })

  it('招聘需求趋势按期汇总并排序', () => {
    const postingValues: StatValueView[] = [
      { entityType: 'REGION', entityId: 0, regionCode: '南京市', period: '2024-06-01', metricValue: 2, rankNo: 1 },
      { entityType: 'REGION', entityId: 0, regionCode: '南京市', period: '2024-05-01', metricValue: 1, rankNo: 1 },
      { entityType: 'REGION', entityId: 0, regionCode: '南京市', period: '2024-06-01', metricValue: 1, rankNo: 1 }
    ]

    expect(buildPostingTrend(postingValues)).toEqual([
      { period: '2024-05-01', value: 1 },
      { period: '2024-06-01', value: 3 }
    ])
  })

  it('全部对象合计趋势按期汇总，供单对象周期不足时兜底', () => {
    expect(buildTotalTrend(values)).toEqual([
      { period: '2024 Q1', value: 55 },
      { period: '2024 Q2', value: 30 }
    ])
  })

  it('月度 period 只展示到月，旧标签保持不变', () => {
    expect(formatPeriod('2024-05-01')).toBe('2024-05')
    expect(formatPeriod('2024 Q1')).toBe('2024 Q1')
  })

  it('关联网络把对象与区域连边并按组合累计权重', () => {
    const graph = buildAssociation(values)

    expect(graph.nodes.filter((node) => node.kind === 'entity')).toHaveLength(3)
    expect(graph.nodes.filter((node) => node.kind === 'region')).toHaveLength(2)
    const edge = graph.edges.find((item) => item.from === 'SKILL#3' && item.to === 'region:江苏/南京')
    expect(edge?.weight).toBe(40)
  })
})

describe('analysis store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
    postMock.mockReset()
  })

  it('生成快照时提交筛选条件并派生口径说明', async () => {
    postMock.mockResolvedValueOnce(snapshot)
    const store = useAnalysisStore()
    Object.assign(store.filters, {
      metricCode: 'SKILL_HEAT',
      province: '江苏',
      city: '南京',
      windowStart: '2024-01-01',
      windowEnd: '2024-06-30'
    })

    await store.build()

    expect(postMock).toHaveBeenCalledWith('/stats/snapshots', {
      metricCode: 'SKILL_HEAT',
      province: '江苏',
      city: '南京',
      windowStart: '2024-01-01',
      windowEnd: '2024-06-30',
      operatorId: 0
    })
    expect(store.heatRows).toHaveLength(3)
    expect(store.scopeNote).toContain('技能热度')
    expect(store.scopeNote).toContain('江苏 / 南京')
    expect(store.scopeNote).toContain('STAT-1')
  })

  it('按 ID 加载历史快照走 GET 并保留批次回溯名单', async () => {
    getMock.mockResolvedValueOnce(snapshot)
    const store = useAnalysisStore()

    await store.load(7)

    expect(getMock).toHaveBeenCalledWith('/stats/snapshots/7')
    expect(store.snapshot?.sourceBatchIds).toEqual([11, 12])
  })
})
