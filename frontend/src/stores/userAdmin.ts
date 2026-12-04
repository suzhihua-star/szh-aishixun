import { defineStore } from 'pinia'
import { ApiError, get, put } from '../api/client'
import type { RoleView, UserView } from '../types/api'

export const useUserAdminStore = defineStore('userAdmin', {
  state: () => ({
    users: [] as UserView[],
    roles: [] as RoleView[],
    selectedId: null as number | null,
    loading: false,
    saving: false,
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
    }
  }
})
