import { createRouter, createWebHistory } from 'vue-router'
import Login from '../views/Login.vue'
import Dashboard from '../views/Dashboard.vue'
import Editor from '../views/Editor.vue'
import Admin from '../views/Admin.vue'
import ShareView from '../views/ShareView.vue'
import { auth } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/documents' },
    { path: '/login', component: Login },
    { path: '/documents', component: Dashboard },
    { path: '/documents/:id', component: Editor },
    { path: '/admin', component: Admin },
    { path: '/share/:token', component: ShareView }
  ]
})

router.beforeEach((to) => {
  if (to.path !== '/login' && !to.path.startsWith('/share/') && !auth.currentToken()) return '/login'
  if (to.path !== '/login' && !to.path.startsWith('/share/') && (!to.query.sid || !to.query.access)) {
    return { path: to.path, params: to.params, query: { ...to.query, ...auth.routeQuery() }, hash: to.hash }
  }
})

export default router
