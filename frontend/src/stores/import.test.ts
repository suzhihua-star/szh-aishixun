import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '../api/client'
import { useImportStore } from '../stores/import'
import { reviewRequired, successBatch, unauthorizedSource, validationFailure } from '../mocks/import.mock'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, post: vi.fn(), get: vi.fn() }
})

import { post } from '../api/client'

const postMock = vi.mocked(post)

describe('import store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    postMock.mockReset()
  })

  it('提交成功后保存批次并记录历史', async () => {
    postMock.mockResolvedValueOnce(successBatch)
    const store = useImportStore()

    const ok = await store.submit({
      sourceCode: 'ZL2024',
      fileName: 'zl.xlsx',
      fileHash: 'hash-1',
      rows: []
    })

    expect(ok).toBe(true)
    expect(store.state).toBe('success')
    expect(store.batch?.batchNo).toBe('IMP202611300900001')
    expect(store.history).toHaveLength(1)
    expect(store.error).toBeNull()
  })

  it('行级校验失败时展示业务文案且不进入成功态', async () => {
    postMock.mockRejectedValueOnce(new ApiError(validationFailure.code, '请求参数不合法'))
    const store = useImportStore()

    const ok = await store.submit({
      sourceCode: 'ZL2024',
      fileName: 'bad.xlsx',
      fileHash: 'hash-2',
      rows: []
    })

    expect(ok).toBe(false)
    expect(store.state).toBe('error')
    expect(store.error).toBe('请求参数不合法')
    expect(store.batch).toBeNull()
  })

  it('未授权来源提示来源准入失败', async () => {
    postMock.mockRejectedValueOnce(new ApiError(unauthorizedSource.code, '数据来源未授权，无法入库'))
    const store = useImportStore()

    await store.submit({ sourceCode: 'BAD', fileName: 'x.xlsx', fileHash: 'h', rows: [] })

    expect(store.error).toBe('数据来源未授权，无法入库')
    expect(store.needsReview).toBe(false)
  })

  it('需要安全管理员复核时置 needsReview', async () => {
    postMock.mockRejectedValueOnce(new ApiError(reviewRequired.code, '该操作需要安全管理员复核'))
    const store = useImportStore()

    await store.submit({ sourceCode: 'ZL2024', fileName: 'x.xlsx', fileHash: 'h', rows: [] })

    expect(store.state).toBe('error')
    expect(store.needsReview).toBe(true)
  })
})
