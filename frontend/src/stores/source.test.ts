import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '../api/client'
import { useSourceStore } from './source'
import type { SourceView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get, post } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)

const source: SourceView = {
  id: 52,
  code: 'ZL2026',
  name: '测试来源',
  type: 'PLATFORM_PUBLIC',
  authorized: false,
  authorizationDate: null,
  status: 'ACTIVE',
  complianceNote: null
}

describe('source store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
    postMock.mockReset()
  })

  it('授权成功后刷新来源列表', async () => {
    postMock.mockResolvedValueOnce({ ...source, authorized: true })
    getMock.mockResolvedValueOnce([{ ...source, authorized: true }])
    const store = useSourceStore()

    const ok = await store.authorize(52, 'DOC-2026-01')

    expect(ok).toBe(true)
    expect(postMock).toHaveBeenCalledWith('/sources/52/authorize', { docRef: 'DOC-2026-01' })
    expect(getMock).toHaveBeenCalledWith('/sources')
    expect(store.items[0]?.authorized).toBe(true)
    expect(store.error).toBeNull()
  })

  it('无权授权时保留服务端错误并返回 false', async () => {
    postMock.mockRejectedValueOnce(new ApiError(2003, '仅系统管理员可授权数据来源'))
    const store = useSourceStore()

    const ok = await store.authorize(52, '')

    expect(ok).toBe(false)
    expect(store.error).toBe('仅系统管理员可授权数据来源')
    expect(getMock).not.toHaveBeenCalled()
  })
})
