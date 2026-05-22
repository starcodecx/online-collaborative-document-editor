<template>
  <div class="login-page">
    <section class="panel login-box">
      <p class="meta">毕业设计演示系统</p>
      <h1>在线协同文档编辑平台</h1>
      <div class="quick-users">
        <button class="ghost" @click="useAccount('admin')">管理员</button>
        <button class="ghost" @click="useAccount('alice')">Alice</button>
        <button class="ghost" @click="useAccount('bob')">Bob</button>
      </div>
      <div class="grid" style="margin-top:18px">
        <label>用户名<input v-model="form.username" placeholder="admin / alice / bob" /></label>
        <label>密码<input v-model="form.password" type="password" placeholder="默认 123456" /></label>
        <button @click="login">登录系统</button>
        <button class="ghost" @click="register">注册新用户</button>
        <p class="meta">提示：不同浏览器窗口可分别登录不同账号，方便演示协同与权限。</p>
        <p v-if="error" class="meta" style="color:#dc2626">{{ error }}</p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http } from '../api/http'
import { auth } from '../stores/auth'

const router = useRouter()
const form = reactive({ username: 'alice', password: '123456' })
const error = ref('')

function useAccount(username) {
  form.username = username
  form.password = '123456'
}

async function login() {
  error.value = ''
  try {
    const res = await http.post('/auth/login', form)
    auth.set(res.data)
    router.push({ path: '/documents', query: auth.routeQuery() })
  } catch (err) {
    error.value = err.message
  }
}

async function register() {
  error.value = ''
  try {
    await http.post('/auth/register', { ...form, nickname: form.username })
    await login()
  } catch (err) {
    error.value = err.message
  }
}
</script>
