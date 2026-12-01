import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useReviewStore } from '../stores/review'
import type { ReviewView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn() }
})

import { get, post } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)

const pending: ReviewView[] = [
  { id: 1, status: 'PENDING', reviewType: 'OVERWRITE_IMPORT', reason: '覆盖 2 条', reviewedBy: null },
  { id: 2, status: 'PENDING', reviewType: 'PERM_CHANGE', reason: '授权数据源', reviewedBy: null }
]

describe('review store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
    postMock.mockReset()
  })

  it('只把 PENDING 计入待复核数量', async () => {
    getMock.mockResolvedValueOnce(pending)
    const store = useReviewStore()

    await store.fetchAll()

    expect(store.items).toHaveLength(2)
    expect(store.pendingCount).toBe(2)
  })

  it('复核通过后就地更新状态，不再计入待办', async () => {
    getMock.mockResolvedValueOnce(pending)
    postMock.mockResolvedValueOnce({ ...pending[0], status: 'APPROVED', reviewedBy: 9 })
    const store = useReviewStore()

    await store.fetchAll()
    const ok = await store.decide(1, true, '核验无误')

    expect(ok).toBe(true)
    expect(store.items.find((item) => item.id === 1)?.status).toBe('APPROVED')
    expect(store.pendingCount).toBe(1)
  })
})
