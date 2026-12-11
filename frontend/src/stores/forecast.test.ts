import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useForecastStore } from './forecast'
import type { AlertView, ForecastModelView, ForecastSnapshotSummary, ForecastSnapshotView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn(), put: vi.fn(), del: vi.fn() }
})

import { del, get, post, put } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)
const putMock = vi.mocked(put)
const delMock = vi.mocked(del)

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

  it('加载预测模型目录并区分可用性', async () => {
    const models: ForecastModelView[] = [
      {
        id: 1,
        modelCode: 'LINEAR',
        modelVersion: 'v1',
        modelName: '线性趋势基线',
        algorithm: '本地 OLS',
        provider: 'LOCAL',
        note: '样本≥30 期',
        available: true,
        minSample: 30,
        unavailableReason: null
      },
      {
        id: 2,
        modelCode: 'MIMO',
        modelVersion: 'v1',
        modelName: 'MiMo 大模型分析',
        algorithm: 'MiMo API',
        provider: 'MIMO',
        note: '样本≥12 期',
        available: false,
        minSample: 12,
        unavailableReason: '未配置 MIMO_API_KEY'
      }
    ]
    getMock.mockResolvedValueOnce(models)
    const store = useForecastStore()

    await store.loadModels()

    expect(getMock).toHaveBeenCalledWith('/forecasts/models')
    expect(store.models).toHaveLength(2)
    expect(store.models[1].available).toBe(false)
  })

  it('加载预测快照列表供下拉选择', async () => {
    const snapshots: ForecastSnapshotSummary[] = [
      {
        snapshotId: 4,
        snapshotNo: 'FC20261211-20300',
        label: null,
        modelCode: 'LINEAR',
        modelName: '线性趋势基线',
        modelVersion: 'v1',
        entityType: 'REGION',
        regionCode: null,
        horizonYears: 1,
        status: 'PUBLISHED',
        dataCutoff: '2026-09-30',
        createdAt: '2026-12-11T10:33:00',
        rowCount: 41,
        createdBy: 1,
        alertCount: 0,
        evaluationMape: 0.08,
        deletedAt: null
      }
    ]
    getMock.mockResolvedValueOnce(snapshots)
    const store = useForecastStore()

    await store.loadSnapshots()

    expect(getMock).toHaveBeenCalledWith('/forecasts', {})
    expect(store.snapshots[0].snapshotId).toBe(4)
    expect(store.snapshots[0].snapshotNo).toBe('FC20261211-20300')
  })

  it('快照管理支持按条件筛选、改名与逻辑删除', async () => {
    const summary: ForecastSnapshotSummary = {
      snapshotId: 4,
      snapshotNo: 'FC20261211-20300',
      label: null,
      modelCode: 'LINEAR',
      modelName: '线性趋势基线',
      modelVersion: 'v1',
      entityType: 'REGION',
      regionCode: null,
      horizonYears: 1,
      status: 'BUILT',
      dataCutoff: '2026-09-30',
      createdAt: '2026-12-11T10:33:00',
      rowCount: 41,
      createdBy: 1,
      alertCount: 2,
      evaluationMape: null,
      deletedAt: null
    }
    getMock.mockResolvedValueOnce([summary])
    putMock.mockResolvedValueOnce({ ...summary, label: '2027 基线' })
    delMock.mockResolvedValueOnce(undefined)
    getMock.mockResolvedValueOnce([{ ...summary, status: 'DELETED', deletedAt: '2026-12-11T16:00:00' }])
    const store = useForecastStore()

    await store.loadSnapshots({ entityType: 'REGION', status: 'BUILT', keyword: '2027', limit: 200 })
    expect(getMock).toHaveBeenCalledWith('/forecasts', {
      entityType: 'REGION',
      status: 'BUILT',
      keyword: '2027',
      limit: 200
    })

    const renamed = await store.renameSnapshot(4, '2027 基线')
    expect(renamed).toBe(true)
    expect(putMock).toHaveBeenCalledWith('/forecasts/4/label?operatorId=0', { label: '2027 基线' })
    expect(store.snapshots[0].label).toBe('2027 基线')

    const deleted = await store.deleteSnapshot(4)
    expect(deleted).toBe(true)
    expect(delMock).toHaveBeenCalledWith('/forecasts/4', { operatorId: 0 })
    expect(store.snapshots[0].status).toBe('DELETED')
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
