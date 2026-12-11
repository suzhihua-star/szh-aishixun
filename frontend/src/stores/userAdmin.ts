import { defineStore } from 'pinia'
import { ApiError, del, get, post, put } from '../api/client'
import type { CreateUserRequest, RoleView, UserView } from '../types/api'

export const useUserAdminStore = defineStore('userAdmin', {
  state: () => ({
    users: [] as UserView[],
    roles: [] as RoleView[],
    selectedId: null as number | null,
    loading: false,
    saving: false,
    creating: false,
    deleting: false,
    error: '',
    notice: ''
  }),
  getters: {
    selected(state): UserView | null {
      return state.users.find((user) => user.id === state.selectedId) ?? null
    },
    roleCodes(state): string[] {
      return state.roles.map((role) => role.roleCode)
    }
  },
  actions: {
    async load(): Promise<void> {
      this.loading = true
      this.error = ''
      try {
        const [users, roles] = await Promise.all([get<UserView[]>('/users'), get<RoleView[]>('/roles')])
        this.users = users
        this.roles = roles
        if (this.selectedId === null && users.length) {
          this.selectedId = users[0].id
        }
      } catch (error) {
        this.error = error instanceof ApiError ? error.message : '加载用户与角色失败'
      } finally {
        this.loading = false
      }
    },
    select(id: number): void {
      this.selectedId = id
      this.notice = ''
      this.error = ''
    },
    async saveRoles(codes: string[]): Promise<boolean> {
      if (this.selectedId === null) {
        return false
      }
      this.saving = true
      this.error = ''
      this.notice = ''
      try {
        const updated = await put<UserView>(`/users/${this.selectedId}/roles`, { roleCodes: codes })
        this.users = this.users.map((user) => (user.id === updated.id ? updated : user))
        this.notice = `已保存 ${updated.username} 的角色`
        return true
      } catch (error) {
        this.error = error instanceof ApiError ? error.message : '保存角色失败'
        return false
      } finally {
        this.saving = false
      }
    },
    async createUser(payload: CreateUserRequest): Promise<boolean> {
      this.creating = true
      this.error = ''
      this.notice = ''
      try {
        const created = await post<UserView>('/users', payload)
        this.users = [...this.users, created].sort((a, b) => a.id - b.id)
        this.selectedId = created.id
        this.notice = `已创建账号 ${created.username}`
        return true
      } catch (error) {
        this.error = error instanceof ApiError ? error.message : '创建账号失败'
        return false
      } finally {
        this.creating = false
      }
    },
    async deleteUser(id: number): Promise<boolean> {
      this.deleting = true
      this.error = ''
      this.notice = ''
      try {
        const updated = await del<UserView>(`/users/${id}`)
        this.users = this.users.map((user) => (user.id === updated.id ? updated : user))
        if (this.selectedId === updated.id) {
          this.selectedId = updated.id
        }
        this.notice = `已停用账号 ${updated.username}`
        return true
      } catch (error) {
        this.error = error instanceof ApiError ? error.message : '停用账号失败'
        return false
      } finally {
        this.deleting = false
      }
    }
  }
})
