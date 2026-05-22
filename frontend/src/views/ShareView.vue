<template>
  <main class="share-page">
    <section class="share-card public-share-card">
      <div class="share-head">
        <div>
          <h1>{{ info?.title || '文档分享' }}</h1>
          <p class="meta" v-if="info?.ownerName">分享者：{{ info.ownerName }}</p>
        </div>
        <button class="ghost" @click="$router.push('/login')">返回登录</button>
      </div>

      <div v-if="loading" class="share-state">正在加载分享链接...</div>
      <div v-else-if="error" class="share-error">{{ error }}</div>

      <template v-else>
        <div v-if="needPassword && !verified" class="share-password-box">
          <p>该文档开启了密码保护，请输入访问密码。</p>
          <input v-model="password" type="password" placeholder="请输入分享密码" @keyup.enter="verify" />
          <button @click="verify">查看文档</button>
        </div>

        <div v-show="verified" class="share-viewer-wrap">
          <p class="meta">只读分享视图。通过分享链接打开的用户只能查看，不能编辑文档。</p>
          <div ref="viewerContainer" class="share-quill-viewer"></div>
        </div>
      </template>
    </section>
  </main>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import Quill from 'quill'
import { http } from '../api/http'

const route = useRoute()
const info = ref(null)
const password = ref('')
const needPassword = ref(false)
const verified = ref(false)
const loading = ref(true)
const error = ref('')
const viewerContainer = ref(null)
let viewer = null

onMounted(loadShare)

async function loadShare() {
  loading.value = true
  error.value = ''
  try {
    const res = await http.get(`/share/${route.params.token}`)
    info.value = res.data
    needPassword.value = Boolean(res.data.requirePassword)
    if (!needPassword.value) {
      await verify()
    }
  } catch (err) {
    error.value = err.message || '分享链接不可用'
  } finally {
    loading.value = false
  }
}

async function verify() {
  error.value = ''
  try {
    const res = await http.post(`/share/${route.params.token}/verify`, { password: password.value })
    info.value = res.data
    verified.value = true
    await renderContent(res.data.content)
  } catch (err) {
    error.value = err.message || '无法打开分享文档'
  }
}

async function renderContent(delta) {
  await nextTick()
  if (!viewerContainer.value) return
  if (!viewer) {
    viewer = new Quill(viewerContainer.value, {
      theme: 'snow',
      readOnly: true,
      modules: { toolbar: false }
    })
  }
  viewer.setContents(delta && Array.isArray(delta.ops) ? delta : { ops: [{ insert: '\n' }] }, 'silent')
}
</script>
