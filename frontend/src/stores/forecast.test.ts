import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useForecastStore } from '../stores/forecast'
import type { ForecastView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get } from '../api/client'

const getMock = vi.mocked(get)

const snapshot: ForecastView = {
  snapshotId: 5,
  modelId: 1,
  status: 'PUBLISHED',
  horizonYears: 2,
  sampleSize: 36,
  results: [
    {
      entityType: 'SKILL',
      entityId: 3,
      regionCode: '江苏/南京',
      forecastYear: 2027,
      value: 412,
      lowerBound: 380,
      upperBound: 444,
      insufficient: false,
      methodNote: '线性趋势 + 95% 区间'
    },
    {
      entityType: 'SKILL',
      entityId: 9,
      regionCode: '江苏/南京',
      forecastYear: 2027,
      value: null,
      lowerBound: null,
      upperBound: null,
      insufficient: true,
      methodNote: '样本不足，仅给趋势参考'
    }
  ]
}

describe('forecast store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
  })

  it('有区间的结果展示数值与上下界', async () => {
    getMock.mockResolvedValueOnce(snapshot)
    const store = useForecastStore()
    await store.load(5)

    expect(store.label(store.results[0])).toBe('412（380 ~ 444）')
  })

  it('样本不足的结果降级为趋势参考且不展示数值', async () => {
    getMock.mockResolvedValueOnce(snapshot)
    const store = useForecastStore()
    await store.load(5)

    expect(store.insufficientCount).toBe(1)
    expect(store.hasInterval).toBe(false)
    expect(store.label(store.results[1])).toContain('趋势参考')
  })
})
