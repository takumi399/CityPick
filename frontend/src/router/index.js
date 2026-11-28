import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import CommunityLayout from '@/layouts/CommunityLayout.vue'
import AdminLayout from '@/layouts/AdminLayout.vue'

const routes = [
  {
    path: '/',
    component: CommunityLayout,
    children: [
      {
        path: '',
        name: 'Discover',
        component: () => import('@/views/DiscoverView.vue'),
        meta: { title: '发现好去处' },
      },
      {
        path: 'following',
        name: 'Following',
        component: () => import('@/views/FollowingView.vue'),
        meta: { title: '关注动态' },
      },
      {
        path: 'hot',
        name: 'Hot',
        component: () => import('@/views/HotView.vue'),
        meta: { title: '7日实时热榜' },
      },
      {
        path: 'notes/:id',
        name: 'NoteDetail',
        component: () => import('@/views/NoteDetailView.vue'),
        meta: { title: '探店笔记详情' },
      },
      {
        path: 'publish',
        name: 'PublishNote',
        component: () => import('@/views/PublishView.vue'),
        meta: { title: '创作探店笔记', requiresAuth: true },
      },
      {
        path: 'notes/:id/edit',
        name: 'EditNote',
        component: () => import('@/views/PublishView.vue'),
        meta: { title: '编辑探店笔记', requiresAuth: true },
      },
      {
        path: 'users/:id',
        name: 'UserProfile',
        component: () => import('@/views/ProfileView.vue'),
        meta: { title: '成员主页' },
      },
      {
        path: 'login',
        name: 'Login',
        component: () => import('@/views/LoginView.vue'),
        meta: { title: '登录与注册' },
      },
    ],
  },
  {
    path: '/admin',
    component: AdminLayout,
    redirect: '/admin/overview',
    meta: { requiresAuth: true, requiresAdmin: true },
    children: [
      {
        path: 'overview',
        name: 'AdminOverview',
        component: () => import('@/views/admin/OverviewView.vue'),
        meta: { title: '运营概览', requiresAuth: true, requiresAdmin: true },
      },
      {
        path: 'notes',
        name: 'AdminNotes',
        component: () => import('@/views/admin/NotesManageView.vue'),
        meta: { title: '笔记治理', requiresAuth: true, requiresAdmin: true },
      },
      {
        path: 'channels',
        name: 'AdminChannels',
        component: () => import('@/views/admin/ChannelsManageView.vue'),
        meta: { title: '频道管理', requiresAuth: true, requiresAdmin: true },
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/UsersManageView.vue'),
        meta: { title: '成员管理', requiresAuth: true, requiresAdmin: true },
      },
      {
        path: 'audit-logs',
        name: 'AdminAuditLogs',
        component: () => import('@/views/admin/AuditLogsView.vue'),
        meta: { title: '审计日志', requiresAuth: true, requiresAdmin: true },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/',
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    return { top: 0 }
  },
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  if (!authStore.initialized) {
    await authStore.init()
  }

  if (to.meta?.requiresAuth && !authStore.isAuthenticated) {
    return {
      path: '/login',
      query: { redirect: to.fullPath },
    }
  }

  if (to.meta?.requiresAdmin && !authStore.isAdmin) {
    ElMessage.warning('该页面仅限管理员访问')
    return { path: '/' }
  }

  if (to.name === 'Login' && authStore.isAuthenticated) {
    return { path: '/' }
  }

  if (to.meta?.title) {
    document.title = `${to.meta.title} · CityPick 城觅`
  }
  return true
})

export default router
