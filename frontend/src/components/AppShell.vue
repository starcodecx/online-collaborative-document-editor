<template>
  <div class="shell">
    <aside class="sidebar">
      <div class="brand">协同文档平台</div>
      <nav>
        <router-link to="/documents">文档</router-link>
        <router-link v-if="auth.user?.role === 'ADMIN'" to="/admin">后台</router-link>
      </nav>
      <div class="account">
        <span>{{ auth.user?.nickname || auth.user?.username }}</span>
        <button class="ghost" @click="logout">退出</button>
      </div>
    </aside>
    <main class="main"><slot /></main>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { auth } from '../stores/auth'

const router = useRouter()
function logout() {
  auth.clear()
  router.push('/login')
}
</script>
