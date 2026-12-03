import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useForecastStore } from './forecast'
import type { AlertView, ForecastSnapshotView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get, post } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)

const snapshot: ForecastSnapshotView = {
  snapshotId: 5,
  snapshotNo: 'FC-1',
  status: 'PUBLISHED',
  modelVersion: 'LINEAR/v1',
  rowCount: 36,
  horizonYears: 2,
  results: [
    {
      id: 1,
      forecastYear: 2026,
      value: 412,
      lowerBound: 380,
      upperBound: 444,
      status: 'DRAFT',
      insufficientFlag: false,
      methodNote: '线性趋势 + 95% 区间',
      recomputeValue: null,
      recomputeDiff: 0
    },
    {
      id: 2,
      forecastYear: 2027,
      value: null,
      lowerBound: null,
      upperBound: null,
      status: 'DRAFT',
      insufficientFlag: true,
      methodNote: '样本不足，仅给趋势参考',
      recomputeValue: null,
      recomputeDiff: null
    }
  ]
}

const alert: AlertView = {
  id: 9,
  alertType: 'SKILL_SURGE',
  entityType: 'SKILL',
  entityId: 3,
  regionCode: '江苏/南京',
  direction: 'UP',
  magnitude: 0.34,
  thresholdJson: '{"rate":0.20,"sample":30}',
  basis: '预测增速 34%，阈值 20%',
  forecastResultId: 1,
  status: 'OPEN',
  closedBy: null,
  closedAt: null,
  closeReason: null
}

describe('forecast store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
    postMock.mockReset()
  })

  it('有区间的结果展示数值与上下界', () => {
    const store = useForecastStore()
    store.snapshot = snapshot

    expect(store.label(store.results[0])).toBe('412（380 ~ 444）')
  })

  it('样本不足的结果降级为趋势参考且不展示数值', () => {
    const store = useForecastStore()
    store.snapshot = snapshot

    expect(store.insufficientCount).toBe(1)
    expect(store.hasInterval).toBe(false)
    expect(store.label(store.results[1])).toContain('趋势参考')
  })

  it('排行把无点估计的行排在最后', () => {
    const store = useForecastStore()
    store.snapshot = {
      ...snapshot,
      results: [
        snapshot.results[1],
        { ...snapshot.results[0], id: 3, value: 500, forecastYear: 2025 },
        snapshot.results[0]
      ]
    }

    expect(store.ranking.map((row) => row.id)).toEqual([3, 1, 2])
  })

  it('发布提交对象、区域、年限与模型版本', async () => {
    postMock.mockResolvedValueOnce(snapshot)
    const store = useForecastStore()

    const ok = await store.publish({
      entityType: 'SKILL',
      entityId: 3,
      regionCode: '江苏/南京',
      horizonYears: 2,
      modelCode: 'LINEAR',
      modelVersion: 'v1',
      dataCutoff: '2024-12-31',
      operatorId: 7
    })

    expect(ok).toBe(true)
    expect(postMock).toHaveBeenCalledWith('/forecasts/publish', {
      entityType: 'SKILL',
      entityId: 3,
      regionCode: '江苏/南京',
      horizonYears: 2,
      modelCode: 'LINEAR',
      modelVersion: 'v1',
      dataCutoff: '2024-12-31',
      operatorId: 7
    })
    expect(store.snapshot?.snapshotNo).toBe('FC-1')
  })

  it('预警加载与关闭都走统一响应体', async () => {
    getMock.mockResolvedValueOnce([alert])
    postMock.mockResolvedValueOnce({ ...alert, status: 'CLOSED', closeReason: '已处理' })
    const store = useForecastStore()

    await store.loadAlerts('OPEN')
    expect(getMock).toHaveBeenCalledWith('/alerts', { status: 'OPEN', limit: 100 })

    const ok = await store.closeAlert(9, '已处理')
    expect(ok).toBe(true)
    expect(postMock).toHaveBeenCalledWith('/alerts/9/close', { reason: '已处理' })
    expect(store.alerts[0].status).toBe('CLOSED')
  })
})
