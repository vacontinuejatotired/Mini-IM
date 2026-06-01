<template>
  <LoginView v-if="!isLoggedIn" @login-success="onLoginSuccess" />
  <ChatView v-else @logout="onLogout" />
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElLoading } from 'element-plus'
import LoginView from './views/LoginView.vue'
import ChatView from './views/ChatView.vue'
import { useChatStore } from './stores/chat.js'

const store = useChatStore()
const isLoggedIn = ref(false)

onMounted(async () => {
  // 尝试从 localStorage 恢复登录态
  const restored = await store.restoreSession()
  if (restored) {
    isLoggedIn.value = true
  }
})

function onLoginSuccess() {
  isLoggedIn.value = true
}

function onLogout() {
  isLoggedIn.value = false
}
</script>
