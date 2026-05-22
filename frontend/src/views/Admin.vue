<template>
  <AppShell>
    <div class="toolbar">
      <div>
        <h2 style="margin:0">后台管理</h2>
        <p class="meta">用户管理、文档统计、存储监控、系统日志</p>
      </div>
      <button @click="load">刷新</button>
    </div>
    <section class="grid stats" style="margin-bottom:16px">
      <div class="stat">用户数<strong>{{ stats.users }}</strong></div>
      <div class="stat">文档数<strong>{{ stats.documents }}</strong></div>
      <div class="stat">日志数<strong>{{ stats.logs }}</strong></div>
      <div class="stat">在线用户<strong>{{ stats.onlineUsers }}</strong></div>
    </section>
    <section class="panel" style="margin-bottom:16px">
      <h3>用户管理</h3>
      <table>
        <thead><tr><th>ID</th><th>用户名</th><th>昵称</th><th>角色</th><th>状态</th></tr></thead>
        <tbody>
          <tr v-for="u in users" :key="u.id">
            <td>{{ u.id }}</td><td>{{ u.username }}</td><td>{{ u.nickname }}</td><td>{{ u.role }}</td><td>{{ u.status }}</td>
          </tr>
        </tbody>
      </table>
    </section>
    <section class="panel">
      <h3>系统日志</h3>
      <table>
        <thead><tr><th>时间</th><th>用户</th><th>动作</th><th>对象</th><th>详情</th></tr></thead>
        <tbody>
          <tr v-for="l in logs" :key="l.id">
            <td>{{ l.createdAt }}</td><td>{{ l.userId }}</td><td>{{ l.action }}</td><td>{{ l.targetType }}#{{ l.targetId }}</td><td>{{ l.detail }}</td>
          </tr>
        </tbody>
      </table>
    </section>
  </AppShell>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import AppShell from '../components/AppShell.vue'
import { http } from '../api/http'

const stats = ref({})
const users = ref([])
const logs = ref([])

async function load() {
  stats.value = (await http.get('/admin/stats')).data
  users.value = (await http.get('/admin/users')).data
  logs.value = (await http.get('/admin/logs')).data
}

onMounted(load)
</script>
