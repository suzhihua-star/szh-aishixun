<script setup lang="ts">
import { ref, watch } from 'vue'
import type { CreateUserRequest, RoleView } from '../types/api'

const props = defineProps<{
  open: boolean
  roles: RoleView[]
  submitting: boolean
}>()

const emit = defineEmits<{
  close: []
  submit: [payload: CreateUserRequest]
}>()

const username = ref('')
const displayName = ref('')
const password = ref('')
const selectedRoles = ref<string[]>([])
const validationError = ref('')

watch(
  () => props.open,
  (open) => {
    if (!open) {
      return
    }
    username.value = ''
    displayName.value = ''
    password.value = ''
    selectedRoles.value = []
    validationError.value = ''
  }
)

function toggleRole(code: string): void {
  const index = selectedRoles.value.indexOf(code)
  if (index >= 0) {
    selectedRoles.value.splice(index, 1)
  } else {
    selectedRoles.value.push(code)
  }
}

function onSubmit(): void {
  const account = username.value.trim()
  const name = displayName.value.trim()
  if (!account) {
    validationError.value = '请填写登录账号'
    return
  }
  if (!/^[A-Za-z0-9._-]{3,64}$/.test(account)) {
    validationError.value = '账号应为 3–64 位字母、数字、点、下划线或连字符'
    return
  }
  if (!name) {
    validationError.value = '请填写姓名'
    return
  }
  if (password.value.length < 8 || password.value.length > 64) {
    validationError.value = '初始口令长度应为 8–64 位'
    return
  }
  if (!selectedRoles.value.length) {
    validationError.value = '至少选择一个角色，否则账号无法进入业务页面'
    return
  }
  validationError.value = ''
  emit('submit', {
    username: account,
    displayName: name,
    password: password.value,
    roleCodes: [...selectedRoles.value]
  })
}
</script>

<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="modal-mask" @click.self="emit('close')">
        <div class="modal modal-user" role="dialog" aria-modal="true" aria-labelledby="user-create-title">
          <header class="modal-head">
            <div>
              <p class="modal-kicker">SYSTEM / ACCOUNT</p>
              <h3 id="user-create-title">新增账号</h3>
            </div>
            <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
          </header>

          <div class="modal-body">
            <p class="muted">账号唯一，口令使用 BCrypt 存储；创建与角色授予都会写入审计（AC-28）。</p>

            <div class="form-grid">
              <label>
                <span>登录账号 <span class="required">*</span></span>
                <input v-model="username" maxlength="64" autocomplete="off" placeholder="例如 zhangsan" />
              </label>
              <label>
                <span>姓名 <span class="required">*</span></span>
                <input v-model="displayName" maxlength="64" placeholder="例如 张三" />
              </label>
              <label class="span-2">
                <span>初始口令 <span class="required">*</span></span>
                <input
                  v-model="password"
                  type="password"
                  maxlength="64"
                  autocomplete="new-password"
                  placeholder="8–64 位，交给使用者后请尽快修改"
                />
              </label>
            </div>

            <fieldset class="role-picker">
              <legend>角色（至少一个）</legend>
              <label v-for="role in roles" :key="role.id" class="role-option">
                <input
                  type="checkbox"
                  :checked="selectedRoles.includes(role.roleCode)"
                  @change="toggleRole(role.roleCode)"
                />
                <span>
                  <strong>{{ role.roleName }}</strong>
                  <em class="mono">{{ role.roleCode }}</em>
                  <small class="muted">{{ role.permissionCount }} 项权限</small>
                </span>
              </label>
            </fieldset>

            <p v-if="validationError" class="error-state" role="alert">{{ validationError }}</p>
          </div>

          <footer class="modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="emit('close')">
              取消
            </button>
            <button class="button" type="button" :disabled="submitting" @click="onSubmit">
              {{ submitting ? '正在创建…' : '创建账号' }}
            </button>
          </footer>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<style scoped>
.modal-user {
  width: min(620px, 94vw);
}

.modal-user .modal-body {
  max-height: calc(92vh - 132px);
  overflow-y: auto;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 16px;
}

.form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-weight: 600;
}

.form-grid input {
  font-weight: 400;
}

.span-2 {
  grid-column: span 2;
}

.required {
  color: #b42318;
}

.role-picker {
  margin-top: 16px;
  max-height: 240px;
  overflow: auto;
  border: 1px solid var(--border, #e5e7eb);
  border-radius: 8px;
  padding: 12px;
}

.role-option {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 6px 0;
}

.role-option span {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.role-option em {
  font-style: normal;
  font-size: 12px;
}

@media (max-width: 640px) {
  .form-grid {
    grid-template-columns: 1fr;
  }

  .span-2 {
    grid-column: span 1;
  }
}
</style>
