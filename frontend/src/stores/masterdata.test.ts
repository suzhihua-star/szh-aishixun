import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useMasterDataStore } from '../stores/masterdata'
import { traceSample } from '../mocks/masterdata.mock'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get } from '../api/client'

const getMock = vi.mocked(get)

describe('masterdata store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
  })

  it('溯源信息含来源、批次、时间与操作人', async () => {
    getMock.mockResolvedValueOnce(traceSample)
    const store = useMasterDataStore()

    await store.loadTrace(7)

    expect(store.trace?.sourceName).toBe('智联招聘（公开信息）')
    expect(store.trace?.batchNo).toBe('IMP202611300900001')
    expect(store.trace?.importedAt).toBeTruthy()
    expect(store.trace?.importedBy).toBe(77)
    expect(store.hasHistory).toBe(true)
    expect(store.currentVersion).toBe(2)
  })

  it('版本链按版本号倒序，便于时间线展示', async () => {
    getMock.mockResolvedValueOnce(traceSample)
    const store = useMasterDataStore()

    await store.loadTrace(7)

    expect(store.versions.map((item) => item.versionNo)).toEqual([2, 1])
  })
})
