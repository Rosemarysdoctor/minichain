import { createApp } from 'vue'
import App from './App.vue'
import router from './router'

// Vant 全量引入（也可按需引入减小体积）
import Vant from 'vant'
import 'vant/lib/index.css'
import './styles/global.css'

const app = createApp(App)
app.use(Vant)
app.use(router)
app.mount('#app')
