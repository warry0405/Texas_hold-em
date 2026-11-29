import { createRouter, createWebHistory } from 'vue-router'
import { bootstrap, session } from './stores/session'
import LoginView from './views/LoginView.vue'
import RegisterView from './views/RegisterView.vue'
import LobbyView from './views/LobbyView.vue'
import TableView from './views/TableView.vue'
import ProfileView from './views/ProfileView.vue'
import HistoryView from './views/HistoryView.vue'
import RulesView from './views/RulesView.vue'
import DecksView from './views/DecksView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/lobby' },
    { path: '/login', component: LoginView, meta: { public: true } },
    { path: '/register', component: RegisterView, meta: { public: true } },
    { path: '/lobby', component: LobbyView },
    { path: '/rooms/:roomId', component: TableView },
    { path: '/me', component: ProfileView },
    { path: '/history', component: HistoryView },
    { path: '/rules', component: RulesView },
    { path: '/decks', component: DecksView },
    { path: '/:pathMatch(.*)*', redirect: '/lobby' },
  ],
})

router.beforeEach(async (to) => {
  await bootstrap()
  if (!session.me && !to.meta.public) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (session.me && to.meta.public) {
    return '/lobby'
  }
  return true
})
