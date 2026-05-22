import { createApp } from 'vue'
import 'quill/dist/quill.snow.css'
import './styles/app.css'
import App from './App.vue'
import router from './router'

createApp(App).use(router).mount('#app')
