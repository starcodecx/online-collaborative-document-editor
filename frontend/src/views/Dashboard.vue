<template>
  <AppShell>
    <div class="toolbar">
      <div>
        <h2 style="margin:0">我的文档</h2>
        <p class="meta">创建、管理、分享和进入协同编辑</p>
      </div>
      <div class="actions">
        <input ref="fileInput" type="file" accept=".txt,.docx" style="display:none" @change="importFile" />
        <button class="secondary" @click="fileInput.click()">导入</button>
        <button @click="createDoc">新建文档</button>
      </div>
    </div>
    <div class="grid doc-grid">
      <article v-for="doc in documents" :key="doc.id" class="doc-card">
        <h3>{{ doc.title }}</h3>
        <p class="meta">所有者：{{ doc.owner_name || doc.ownerName }} · {{ doc.visibility }}</p>
        <p class="meta">{{ doc.summary || '暂无摘要' }}</p>
        <div class="actions">
          <button @click="$router.push(`/documents/${doc.id}`)">打开</button>
          <button class="ghost" @click="rename(doc)">重命名</button>
          <button class="danger" @click="remove(doc)">删除</button>
        </div>
      </article>
    </div>
  </AppShell>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import AppShell from '../components/AppShell.vue'
import { http } from '../api/http'
import { auth } from '../stores/auth'

const documents = ref([])
const fileInput = ref(null)

async function load() {
  documents.value = (await http.get('/documents')).data
}

async function createDoc() {
  const title = prompt('文档标题', '毕业设计协作文档')
  if (!title) return
  const res = await http.post('/documents', { title, visibility: 'PRIVATE' })
  await load()
  location.href = auth.scopedLocation(`/documents/${res.data.id}`)
}

async function rename(doc) {
  const title = prompt('新标题', doc.title)
  if (!title) return
  await http.put(`/documents/${doc.id}`, { title })
  await load()
}

async function remove(doc) {
  if (!confirm(`确定删除《${doc.title}》？`)) return
  await http.delete(`/documents/${doc.id}`)
  await load()
}

async function importFile(event) {
  const file = event.target.files?.[0]
  if (!file) return
  const data = new FormData()
  data.append('file', file)
  await http.post('/documents/import', data)
  event.target.value = ''
  await load()
}

onMounted(load)
</script>
