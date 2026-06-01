<template>
  <div class="login-page">
    <div class="login-card">
      <!-- Logo / 标题 -->
      <div class="login-header">
        <div class="logo">
          <svg viewBox="0 0 48 48" width="48" height="48" fill="none">
            <rect x="4" y="10" width="40" height="28" rx="8" stroke="currentColor" stroke-width="2.5"/>
            <path d="M14 20h20M14 27h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
            <circle cx="36" cy="33" r="6" fill="var(--accent)" stroke="var(--bg-primary)" stroke-width="2"/>
            <path d="M36 30v6M33 33h6" stroke="#fff" stroke-width="1.8" stroke-linecap="round"/>
          </svg>
        </div>
        <h1>Mini-IM</h1>
        <p class="subtitle">轻量级分布式即时通讯</p>
      </div>

      <!-- 表单 -->
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        class="login-form"
        @submit.prevent
      >
        <el-form-item prop="username">
          <el-input
            v-model="form.username"
            placeholder="用户名"
            :prefix-icon="User"
            size="large"
            @keyup.enter="doLogin"
          />
        </el-form-item>

        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码"
            :prefix-icon="Lock"
            size="large"
            show-password
            @keyup.enter="doLogin"
          />
        </el-form-item>

        <el-form-item v-if="isRegistering" prop="nickname">
          <el-input
            v-model="form.nickname"
            placeholder="昵称（可选）"
            :prefix-icon="EditPen"
            size="large"
            @keyup.enter="doRegister"
          />
        </el-form-item>

        <div class="login-actions">
          <el-button
            type="primary"
            size="large"
            :loading="loading"
            :disabled="loading"
            class="btn-action"
            @click="isRegistering ? doRegister() : doLogin()"
          >
            {{ isRegistering ? '注 册' : '登 录' }}
          </el-button>
        </div>

        <div class="login-switch">
          <span class="switch-text">
            {{ isRegistering ? '已有账号？' : '没有账号？' }}
          </span>
          <el-button link type="primary" @click="toggleMode">
            {{ isRegistering ? '去登录' : '去注册' }}
          </el-button>
        </div>
      </el-form>

      <!-- 服务器地址配置 -->
      <div class="server-config">
        <el-button text size="small" @click="showServerConfig = !showServerConfig">
          <Setting style="margin-right:4px" /> 服务器配置
        </el-button>
        <el-collapse-transition>
          <div v-if="showServerConfig" class="config-panel">
            <el-input
              v-model="serverUrl"
              placeholder="服务地址"
              size="small"
            >
              <template #prepend>API</template>
            </el-input>
            <p class="config-hint">默认: http://localhost:8080（开发环境自动代理无需修改）</p>
          </div>
        </el-collapse-transition>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, watch } from 'vue'
import { User, Lock, EditPen, Setting } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { login, register } from '../api/user.js'
import { useChatStore } from '../stores/chat.js'

const emit = defineEmits(['login-success'])
const store = useChatStore()

const formRef = ref(null)
const loading = ref(false)
const isRegistering = ref(false)
const showServerConfig = ref(false)
const serverUrl = ref(localStorage.getItem('mini-im-server') || 'http://localhost:8080')

const form = reactive({
  username: '',
  password: '',
  nickname: '',
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 2, max: 20, message: '用户名长度 2-20 位', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 4, max: 32, message: '密码长度 4-32 位', trigger: 'blur' },
  ],
  nickname: [
    { max: 20, message: '昵称最多 20 位', trigger: 'blur' },
  ],
}

// 切换模式时清空昵称
watch(isRegistering, (val) => {
  if (!val) form.nickname = ''
})

function toggleMode() {
  isRegistering.value = !isRegistering.value
  formRef.value?.clearValidate()
}

function saveServerUrl() {
  localStorage.setItem('mini-im-server', serverUrl.value)
}

async function doLogin() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const token = await login(form.username, form.password)
    saveServerUrl()

    // 从 JWT 解析 userId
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
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await register(
      form.username,
      form.password,
      form.nickname || form.username
    )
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
  align-items: center;
  justify-content: center;
  background:
    radial-gradient(ellipse at 20% 50%, rgba(91, 124, 250, 0.06) 0%, transparent 50%),
    radial-gradient(ellipse at 80% 50%, rgba(91, 124, 250, 0.04) 0%, transparent 50%),
    var(--bg-primary);
}

.login-card {
  width: 400px;
  padding: 40px 36px 28px;
  background: var(--bg-secondary);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow);
}

.login-header {
  text-align: center;
  margin-bottom: 32px;
}

.logo {
  color: var(--accent);
  margin-bottom: 12px;
}

.login-header h1 {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: 1px;
}

.subtitle {
  font-size: 13px;
  color: var(--text-muted);
  margin-top: 4px;
}

.login-form {
  margin-bottom: 8px;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 20px;
}

.login-actions {
  margin-top: 8px;
}

.btn-action {
  width: 100%;
  height: 44px;
  font-size: 15px;
  letter-spacing: 2px;
}

.login-switch {
  text-align: center;
  margin-top: 16px;
}

.switch-text {
  font-size: 13px;
  color: var(--text-muted);
}

.server-config {
  margin-top: 24px;
  text-align: center;
  border-top: 1px solid var(--border);
  padding-top: 16px;
}

.config-panel {
  margin-top: 12px;
  text-align: left;
}

.config-hint {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 6px;
}
</style>
