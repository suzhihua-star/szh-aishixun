<template>
  <div class="login-page">
    <section class="login-hero" aria-hidden="true">
      <div class="hero-brand">
        <span class="brand-mark">
          <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8">
            <path d="M4 19V9m5 10V5m5 14v-7m5 7V3" stroke-linecap="round" />
          </svg>
        </span>
        <span class="brand-text">
          <strong>产业人才数据平台</strong>
          <small>长三角 · 软件与信息技术产业</small>
        </span>
      </div>

      <div class="hero-copy">
        <h1>产业数据库与<br />人才需求预测系统</h1>
        <p>
          把公开招聘数据、岗位技能标签与人才需求预测连成一条可回溯的证据链，
          为专业设置、课程内容与项目资源调整提供依据。
        </p>
      </div>

      <dl class="hero-stats">
        <div class="stat">
          <dt>招聘需求</dt>
          <dd>13,380</dd>
          <span>数据集 13,464 行去重后</span>
        </div>
        <div class="stat">
          <dt>覆盖企业</dt>
          <dd>1,931</dd>
          <span>按企业名称去重</span>
        </div>
        <div class="stat">
          <dt>覆盖城市</dt>
          <dd>270</dd>
          <span>以长三角为主</span>
        </div>
      </dl>

      <p class="hero-foot">数据来源：智联招聘 2024 公开岗位数据（已全量入库）· 演示环境</p>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <header>
          <h2>欢迎登录</h2>
          <p>使用系统账号进入；可见入口与操作权限由角色决定。</p>
        </header>

        <form novalidate @submit.prevent="submit">
          <label class="field">
            <span>账号</span>
            <span class="control">
              <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <circle cx="12" cy="8" r="3.2" />
                <path d="M5 20c.8-3.4 3.5-5 7-5s6.2 1.6 7 5" stroke-linecap="round" />
              </svg>
              <input
                v-model.trim="username"
                name="username"
                autocomplete="username"
                placeholder="请输入账号"
                required
              />
            </span>
          </label>

          <label class="field">
            <span>密码</span>
            <span class="control">
              <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <rect x="5" y="10.5" width="14" height="9" rx="2" />
                <path d="M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5" stroke-linecap="round" />
              </svg>
              <input
                v-model="password"
                name="password"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password"
                placeholder="请输入密码"
                required
              />
              <button
                type="button"
                class="ghost"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                {{ showPassword ? '隐藏' : '显示' }}
              </button>
            </span>
          </label>

          <div class="row">
            <label class="remember">
              <input v-model="remember" type="checkbox" />
              <span>记住账号</span>
            </label>
            <span class="hint">忘记密码请联系系统管理员</span>
          </div>

          <p v-if="auth.error" class="error" role="alert">{{ auth.error }}</p>

          <button class="submit" type="submit" :disabled="auth.loading">
            {{ auth.loading ? '正在登录…' : '登录' }}
          </button>

          <p class="demo">演示账号：admin / admin123（系统管理员）</p>
        </form>
      </div>

      <footer class="panel-foot">数据仅用于教学与评审 · 本地演示环境</footer>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const LAST_USER_KEY = 'njuit.industry.lastUser'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const saved = localStorage.getItem(LAST_USER_KEY)
const username = ref(saved ?? '')
const password = ref('')
const remember = ref(Boolean(saved))
const showPassword = ref(false)

async function submit(): Promise<void> {
  const ok = await auth.login(username.value, password.value)
  if (!ok) {
    return
  }
  if (remember.value) {
    localStorage.setItem(LAST_USER_KEY, username.value)
  } else {
    localStorage.removeItem(LAST_USER_KEY)
  }
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
  await router.push(redirect)
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 1.12fr) minmax(400px, 0.88fr);
  background: #f4f6fa;
}

.login-hero {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 36px;
  padding: 48px 56px;
  color: #eaf2ff;
  background:
    radial-gradient(circle at 18% 22%, rgba(56, 189, 248, 0.22), transparent 42%),
    linear-gradient(150deg, #081a30 0%, #0d2b4e 55%, #123a63 100%);
  overflow: hidden;
}

.login-hero::after {
  content: '';
  position: absolute;
  inset: auto -120px -180px auto;
  width: 460px;
  height: 460px;
  border-radius: 50%;
  border: 1px solid rgba(148, 197, 255, 0.16);
}

.hero-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  color: #7dd3fc;
  background: rgba(148, 197, 255, 0.12);
  border: 1px solid rgba(148, 197, 255, 0.24);
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.brand-text strong {
  font-size: 15px;
  letter-spacing: 0.06em;
}

.brand-text small {
  color: #9db8d6;
  font-size: 12px;
}

.hero-copy {
  margin-top: 24px;
  max-width: 560px;
}

.hero-copy h1 {
  margin: 0 0 18px;
  font-size: 40px;
  line-height: 1.25;
  font-weight: 700;
  letter-spacing: 0.02em;
}

.hero-copy p {
  margin: 0;
  color: #b6cbe3;
  font-size: 14px;
  line-height: 1.9;
}

.hero-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: auto 0 0;
  padding: 0;
}

.stat {
  padding: 16px 14px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(148, 197, 255, 0.18);
}

.stat dt {
  color: #a9c3de;
  font-size: 12px;
}

.stat dd {
  margin: 6px 0 4px;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: 0.02em;
}

.stat span {
  color: #8ea9c6;
  font-size: 11px;
}

.hero-foot {
  margin: 0;
  color: #7f9bb8;
  font-size: 12px;
}

.login-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 24px;
  padding: 48px 32px;
}

.login-card {
  width: 100%;
  max-width: 420px;
  padding: 36px 34px 30px;
  border-radius: 16px;
  background: #ffffff;
  border: 1px solid #e3e9f2;
  box-shadow: 0 18px 48px rgba(15, 40, 74, 0.08);
}

.login-card h2 {
  margin: 0 0 8px;
  font-size: 24px;
  color: #0f2744;
}

.login-card header p {
  margin: 0 0 24px;
  color: #6b7d94;
  font-size: 13px;
}

.field {
  display: block;
  margin-bottom: 16px;
}

.field > span:first-child {
  display: block;
  margin-bottom: 6px;
  color: #3b4f68;
  font-size: 13px;
  font-weight: 600;
}

.control {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  height: 44px;
  border: 1px solid #d8e1ec;
  border-radius: 10px;
  background: #fbfcfe;
  color: #7a8ba1;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.control:focus-within {
  border-color: #2f7fd1;
  box-shadow: 0 0 0 3px rgba(47, 127, 209, 0.14);
  background: #fff;
}

.control input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  color: #10243d;
  font-size: 14px;
}

.control input::placeholder {
  color: #a6b3c4;
}

.ghost {
  border: none;
  background: transparent;
  color: #2f7fd1;
  font-size: 12px;
  cursor: pointer;
  padding: 4px;
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 4px 0 18px;
}

.remember {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #4a5d75;
  font-size: 13px;
}

.hint {
  color: #93a1b3;
  font-size: 12px;
}

.error {
  margin: 0 0 14px;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px solid #f3c9c9;
  background: #fdf2f2;
  color: #a42323;
  font-size: 13px;
}

.submit {
  width: 100%;
  height: 46px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(90deg, #0f3c6b, #1d5c9e);
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 0.04em;
  cursor: pointer;
  transition: transform 0.1s ease, box-shadow 0.15s ease;
}

.submit:hover:not(:disabled) {
  box-shadow: 0 10px 24px rgba(23, 78, 133, 0.28);
}

.submit:disabled {
  opacity: 0.7;
  cursor: progress;
}

.submit:focus-visible {
  outline: 3px solid rgba(47, 127, 209, 0.35);
  outline-offset: 2px;
}

.demo {
  margin: 16px 0 0;
  text-align: center;
  color: #97a4b5;
  font-size: 12px;
}

.panel-foot {
  color: #9aa8ba;
  font-size: 12px;
}

@media (max-width: 960px) {
  .login-page {
    grid-template-columns: 1fr;
  }

  .login-hero {
    display: none;
  }

  .login-panel {
    min-height: 100vh;
    padding: 32px 20px;
  }
}
</style>
