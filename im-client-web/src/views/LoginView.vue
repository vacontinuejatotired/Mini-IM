<template>
  <div class="login-page">
    <!-- 左侧品牌区 -->
    <div class="brand-side">
      <div class="brand-content">
        <div class="brand-logo">
          <svg viewBox="0 0 48 48" width="48" height="48" fill="none">
            <rect x="4" y="10" width="40" height="28" rx="8" stroke="currentColor" stroke-width="2.5"/>
            <path d="M14 20h20M14 27h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
            <circle cx="37" cy="34" r="8" fill="var(--accent)" stroke="var(--bg-primary)" stroke-width="3"/>
            <path d="M37 30v8M33 34h8" stroke="#fff" stroke-width="2" stroke-linecap="round"/>
          </svg>
        </div>
        <h1 class="brand-title">Mini-IM</h1>
        <p class="brand-desc">轻量级分布式即时通讯</p>
        <div class="brand-features">
          <span class="feature-chip">WebSocket</span>
          <span class="feature-chip">分布式</span>
          <span class="feature-chip">低延迟</span>
        </div>
      </div>
    </div>

    <!-- 右侧登录区 -->
    <div class="form-side">
      <div class="form-container">
        <div class="form-header">
          <h2>{{ isRegistering ? '创建账号' : '欢迎回来' }}</h2>
          <p class="form-subtitle">
            {{ isRegistering ? '注册一个新账号开始聊天' : '登录你的账号继续聊天' }}
          </p>
        </div>

        <form class="auth-form" @submit.prevent="isRegistering ? doRegister() : doLogin()">
          <!-- 用户名 -->
          <div class="field">
            <label class="field-label">用户名</label>
            <input
              v-model="form.username"
              type="text"
              placeholder="输入用户名"
              :class="{ 'has-error': errors.username }"
              @input="errors.username = ''"
            />
            <span class="field-error" v-if="errors.username">{{ errors.username }}</span>
          </div>

          <!-- 密码 -->
          <div class="field">
            <label class="field-label">密码</label>
            <input
              v-model="form.password"
              type="password"
              placeholder="输入密码"
              :class="{ 'has-error': errors.password }"
              @input="errors.password = ''"
            />
            <span class="field-error" v-if="errors.password">{{ errors.password }}</span>
          </div>

          <!-- 昵称（注册时） -->
          <div class="field" v-if="isRegistering" style="animation: slideUp 0.25s ease-out;">
            <label class="field-label">昵称</label>
            <input
              v-model="form.nickname"
              type="text"
              placeholder="给自己取个名字（可选）"
            />
          </div>

          <!-- 提交 -->
          <button
            type="submit"
            class="btn btn-primary btn-submit"
            :disabled="loading"
          >
            <span v-if="loading" class="btn-loading" />
            <span v-else>{{ isRegistering ? '注 册' : '登 录' }}</span>
          </button>

          <!-- 切换 -->
          <div class="form-switch">
            <span>{{ isRegistering ? '已有账号？' : '没有账号？' }}</span>
            <button type="button" class="link-btn" @click="toggleMode">
              {{ isRegistering ? '去登录' : '去注册' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { login, register } from '../api/user.js'
import { useChatStore } from '../stores/chat.js'

const emit = defineEmits(['login-success'])
const store = useChatStore()

const loading = ref(false)
const isRegistering = ref(false)

const form = reactive({
  username: '',
  password: '',
  nickname: '',
})

const errors = reactive({
  username: '',
  password: '',
})

watch(isRegistering, () => {
  form.nickname = ''
  errors.username = ''
  errors.password = ''
})

function toggleMode() {
  isRegistering.value = !isRegistering.value
}

function validate() {
  let ok = true
  if (!form.username.trim() || form.username.trim().length < 2) {
    errors.username = '用户名至少 2 位'
    ok = false
  }
  if (!form.password || form.password.length < 4) {
    errors.password = '密码至少 4 位'
    ok = false
  }
  return ok
}

async function doLogin() {
  if (!validate()) return
  loading.value = true
  try {
    const token = await login(form.username, form.password)
    const uid = decodeJwt(token)
    if (!uid) {
      ElMessage.error('登录失败：无法解析令牌')
      return
    }
    await store.initSession({ uid, nickname: form.username, token })
    emit('login-success')
  } catch (e) {
    ElMessage.error(e.message || '登录失败')
  } finally {
    loading.value = false
  }
}

async function doRegister() {
  if (!validate()) return
  loading.value = true
  try {
    await register(form.username, form.password, form.nickname || form.username)
    ElMessage.success('注册成功，请登录')
    isRegistering.value = false
  } catch (e) {
    ElMessage.error(e.message || '注册失败')
  } finally {
    loading.value = false
  }
}

function decodeJwt(tok) {
  try {
    const parts = tok.split('.')
    if (parts.length !== 3) return null
    const payload = JSON.parse(atob(parts[1]))
    return parseInt(payload.sub) || null
  } catch {
    return null
  }
}
</script>

<style scoped>
.login-page {
  height: 100%;
  display: flex;
  background: var(--bg-primary);
}

/* ---------- 左侧品牌 ---------- */
.brand-side {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  background:
    radial-gradient(ellipse at 30% 60%, rgba(255, 107, 53, 0.06) 0%, transparent 60%),
    radial-gradient(ellipse at 70% 40%, rgba(255, 107, 53, 0.04) 0%, transparent 60%);
}

.brand-content {
  text-align: center;
  animation: fadeIn 0.6s ease-out;
}

.brand-logo {
  color: var(--accent);
  margin-bottom: 16px;
  filter: drop-shadow(0 0 20px rgba(255, 107, 53, 0.2));
}

.brand-title {
  font-size: 36px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.5px;
  margin-bottom: 8px;
}

.brand-desc {
  font-size: 15px;
  color: var(--text-secondary);
  margin-bottom: 24px;
}

.brand-features {
  display: flex;
  gap: 8px;
  justify-content: center;
}

.feature-chip {
  padding: 4px 14px;
  border-radius: var(--radius-full);
  background: var(--bg-surface);
  border: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-secondary);
}

/* ---------- 右侧表单 ---------- */
.form-side {
  width: 440px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
  border-left: 1px solid var(--border);
  animation: fadeIn 0.6s ease-out 0.1s both;
}

.form-container {
  width: 100%;
  max-width: 360px;
}

.form-header {
  margin-bottom: 32px;
}

.form-header h2 {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 6px;
}

.form-subtitle {
  font-size: 14px;
  color: var(--text-secondary);
}

/* ---------- 表单字段 ---------- */
.auth-form {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  letter-spacing: 0.3px;
}

.field input {
  width: 100%;
}

.field input.has-error {
  border-color: var(--danger);
  box-shadow: 0 0 0 3px rgba(244, 33, 46, 0.12);
}

.field-error {
  font-size: 12px;
  color: var(--danger);
}

/* ---------- 提交按钮 ---------- */
.btn-submit {
  width: 100%;
  height: 44px;
  font-size: 15px;
  letter-spacing: 1px;
  margin-top: 4px;
}

.btn-loading {
  width: 18px;
  height: 18px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

/* ---------- 切换 ---------- */
.form-switch {
  text-align: center;
  font-size: 13px;
  color: var(--text-muted);
}

.link-btn {
  color: var(--accent);
  font-weight: 600;
  font-size: 13px;
  margin-left: 4px;
}

.link-btn:hover {
  color: var(--accent-hover);
}

/* ---------- 响应式 ---------- */
@media (max-width: 768px) {
  .brand-side {
    display: none;
  }
  .form-side {
    width: 100%;
    border-left: none;
  }
}
</style>
