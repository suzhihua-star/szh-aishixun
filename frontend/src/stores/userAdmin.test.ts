import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useUserAdminStore } from '../stores/userAdmin'
import type { RoleView, UserView } from '../types/api'

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client')
  return { ...actual, get: vi.fn(), post: vi.fn(), put: vi.fn(), del: vi.fn() }
})

import { ApiError, del, get, post, put } from '../api/client'

const getMock = vi.mocked(get)
const postMock = vi.mocked(post)
const putMock = vi.mocked(put)
const delMock = vi.mocked(del)

const users: UserView[] = [
  { id: 1, username: 'admin', displayName: '系统管理员', status: 'ACTIVE', roles: ['SYSTEM_ADMIN'], lastLoginAt: null },
  { id: 2, username: 'teacher', displayName: '张老师', status: 'ACTIVE', roles: ['TEACHER'], lastLoginAt: null }
]

const roles: RoleView[] = [
  { id: 1, roleCode: 'SYSTEM_ADMIN', roleName: '系统管理员', roleType: 'SYSTEM', description: null, permissionCount: 8 },
  { id: 5, roleCode: 'TEACHER', roleName: '教师', roleType: 'BUSINESS', description: null, permissionCount: 3 }
]

describe('user admin store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    getMock.mockReset()
    postMock.mockReset()
    putMock.mockReset()
    delMock.mockReset()
  })

  it('加载用户与角色后默认选中第一个账号', async () => {
    getMock.mockResolvedValueOnce(users).mockResolvedValueOnce(roles)
    const store = useUserAdminStore()

    await store.load()

    expect(store.users).toHaveLength(2)
    expect(store.roles).toHaveLength(2)
    expect(store.selectedId).toBe(1)
  })

  it('创建账号后追加并选中新账号', async () => {
    getMock.mockResolvedValueOnce(users).mockResolvedValueOnce(roles)
    const created: UserView = {
      id: 7,
      username: 'analyst2',
      displayName: '新分析员',
      status: 'ACTIVE',
      roles: ['DATA_ANALYST'],
      lastLoginAt: null
    }
    postMock.mockResolvedValueOnce(created)
    const store = useUserAdminStore()
    await store.load()

    const ok = await store.createUser({
      username: 'analyst2',
      displayName: '新分析员',
      password: 'analyst2-pass',
      roleCodes: ['DATA_ANALYST']
    })

    expect(ok).toBe(true)
    expect(postMock).toHaveBeenCalledWith('/users', {
      username: 'analyst2',
      displayName: '新分析员',
      password: 'analyst2-pass',
      roleCodes: ['DATA_ANALYST']
    })
    expect(store.users.map((user) => user.id)).toEqual([1, 2, 7])
    expect(store.selectedId).toBe(7)
    expect(store.notice).toContain('analyst2')
  })

  it('重复账号时保留错误且不新增行', async () => {
    getMock.mockResolvedValueOnce(users).mockResolvedValueOnce(roles)
    postMock.mockRejectedValueOnce(new ApiError(3003, '账号已存在：teacher'))
    const store = useUserAdminStore()
    await store.load()

    const ok = await store.createUser({
      username: 'teacher',
      displayName: '重复',
      password: 'teacher-pass',
      roleCodes: ['TEACHER']
    })

    expect(ok).toBe(false)
    expect(store.users).toHaveLength(2)
    expect(store.error).toContain('账号已存在')
    expect(store.selectedId).toBe(1)
  })

  it('停用账号后就地更新状态并清空角色', async () => {
    getMock.mockResolvedValueOnce(users).mockResolvedValueOnce(roles)
    const disabled: UserView = { ...users[1], status: 'DISABLED', roles: [] }
    delMock.mockResolvedValueOnce(disabled)
    const store = useUserAdminStore()
    await store.load()

    const ok = await store.deleteUser(2)

    expect(ok).toBe(true)
    expect(delMock).toHaveBeenCalledWith('/users/2')
    expect(store.users.find((user) => user.id === 2)?.status).toBe('DISABLED')
    expect(store.users.find((user) => user.id === 2)?.roles).toEqual([])
    expect(store.notice).toContain('teacher')
  })

  it('保存角色后更新选中账号', async () => {
    getMock.mockResolvedValueOnce(users).mockResolvedValueOnce(roles)
    const updated: UserView = { ...users[1], roles: ['TEACHER', 'DATA_ANALYST'] }
    putMock.mockResolvedValueOnce(updated)
    const store = useUserAdminStore()
    await store.load()
    store.select(2)

    const ok = await store.saveRoles(['TEACHER', 'DATA_ANALYST'])

    expect(ok).toBe(true)
    expect(putMock).toHaveBeenCalledWith('/users/2/roles', { roleCodes: ['TEACHER', 'DATA_ANALYST'] })
    expect(store.users.find((user) => user.id === 2)?.roles).toEqual(['TEACHER', 'DATA_ANALYST'])
  })
})
