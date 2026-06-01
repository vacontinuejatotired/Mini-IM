<template>
  <transition name="app-fade" mode="out-in">
    <!-- 消息追踪调试页 -->
    <TraceView
      v-if="route === 'trace'"
      key="trace"
      @close="route = isLoggedIn ? 'chat' : 'login'"
    />

    <!-- 登录页 -->
    <LoginView
      v-else-if="!isLoggedIn"
      key="login"
      @login-success="onLoginSuccess"
    />

    <!-- 聊天页 -->
    <ChatView
      v-else
      key="chat"
      @logout="onLogout"
      @open-trace="route = 'trace'"
    />
  </transition>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import LoginView from './views/LoginView.vue'
import ChatView from './views/ChatView.vue'
import TraceView from './views/TraceView.vue'
import { useChatStore } from './stores/chat.js'

const store = useChatStore()
const isLoggedIn = ref(false)

// 初始化时直接读 hash，避免 onMounted 延迟导致闪屏
const route = ref(window.location.hash === '#/trace' ? 'trace' : 'login')

onMounted(async () => {
  // 监听 hash 变化
  window.addEventListener('hashchange', () => {
    if (window.location.hash === '#/trace') {
      route.value = 'trace'
    } else if (route.value === 'trace') {
      route.value = isLoggedIn.value ? 'chat' : 'login'
    }
  })

  // 已经在 hash 路由里（trace），跳过登录恢复
  if (window.location.hash === '#/trace') return

  const restored = await store.restoreSession()
  if (restored) {
    isLoggedIn.value = true
    route.value = 'chat'
  }
})

function onLoginSuccess() {
  isLoggedIn.value = true
  route.value = 'chat'
}

function onLogout() {
  isLoggedIn.value = false
  route.value = 'login'
}
</script>

<style>
.app-fade-enter-active,
.app-fade-leave-active {
  transition: opacity 0.2s ease;
}

.app-fade-enter-from,
.app-fade-leave-to {
  opacity: 0;
}
</style>