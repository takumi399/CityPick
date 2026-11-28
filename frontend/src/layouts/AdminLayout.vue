<template>
  <div class="admin-shell">
    <aside class="admin-rail" aria-label="后台导航栏">
      <div class="admin-rail__head">
        <RouterLink to="/admin/overview" class="admin-brand">
          <span class="admin-brand__latin">CITYPICK</span>
          <span class="admin-brand__text">总编室控制台</span>
        </RouterLink>
      </div>

      <nav class="admin-rail__nav">
        <RouterLink to="/admin/overview" class="rail-item" active-class="is-active">
          <el-icon :size="16"><DataAnalysis /></el-icon>
          <span>运营概览</span>
        </RouterLink>
        <RouterLink to="/admin/notes" class="rail-item" active-class="is-active">
          <el-icon :size="16"><Document /></el-icon>
          <span>笔记治理</span>
        </RouterLink>
        <RouterLink to="/admin/channels" class="rail-item" active-class="is-active">
          <el-icon :size="16"><CollectionTag /></el-icon>
          <span>频道管理</span>
        </RouterLink>
        <RouterLink to="/admin/users" class="rail-item" active-class="is-active">
          <el-icon :size="16"><User /></el-icon>
          <span>成员管理</span>
        </RouterLink>
        <RouterLink to="/admin/audit-logs" class="rail-item" active-class="is-active">
          <el-icon :size="16"><Tickets /></el-icon>
          <span>审计日志</span>
        </RouterLink>
      </nav>

      <div class="admin-rail__foot">
        <RouterLink to="/" class="rail-item rail-item--back">
          <el-icon :size="15"><Back /></el-icon>
          <span>返回社区前台</span>
        </RouterLink>
      </div>
    </aside>

    <div class="admin-body">
      <header class="admin-topbar">
        <div class="admin-topbar__left">
          <button
            type="button"
            class="admin-mobile-toggle"
            aria-label="打开管理导航"
            @click="drawerOpen = true"
          >
            <el-icon :size="18"><Menu /></el-icon>
          </button>
          <h1 class="admin-topbar__title">{{ pageTitle }}</h1>
        </div>

        <div class="admin-topbar__right">
          <RouterLink to="/" class="cp-btn cp-btn--ghost admin-back-pill">
            <el-icon :size="14"><Back /></el-icon>
            <span>社区前台</span>
          </RouterLink>
          <div class="admin-user-chip">
            <UserAvatar
              :src="authStore.user?.avatarUrl"
              :name="authStore.user?.nickname || authStore.user?.username"
              :size="24"
            />
            <span class="admin-user-chip__name">{{ authStore.user?.nickname || '管理员' }}</span>
          </div>
          <button type="button" class="cp-btn cp-btn--ghost admin-logout-btn" @click="handleLogout">
            <el-icon :size="14"><SwitchButton /></el-icon>
            <span>退出</span>
          </button>
        </div>
      </header>

      <main class="admin-content">
        <RouterView />
      </main>
    </div>

    <el-drawer v-model="drawerOpen" direction="ltr" size="240px" :with-header="false">
      <div class="admin-drawer-rail">
        <div class="admin-rail__head">
          <span class="admin-brand">
            <span class="admin-brand__latin">CITYPICK</span>
            <span class="admin-brand__text">总编室控制台</span>
          </span>
        </div>
        <nav class="admin-rail__nav">
          <RouterLink to="/admin/overview" class="rail-item" active-class="is-active" @click="drawerOpen = false">
            <el-icon :size="16"><DataAnalysis /></el-icon>
            <span>运营概览</span>
          </RouterLink>
          <RouterLink to="/admin/notes" class="rail-item" active-class="is-active" @click="drawerOpen = false">
            <el-icon :size="16"><Document /></el-icon>
            <span>笔记治理</span>
          </RouterLink>
          <RouterLink to="/admin/channels" class="rail-item" active-class="is-active" @click="drawerOpen = false">
            <el-icon :size="16"><CollectionTag /></el-icon>
            <span>频道管理</span>
          </RouterLink>
          <RouterLink to="/admin/users" class="rail-item" active-class="is-active" @click="drawerOpen = false">
            <el-icon :size="16"><User /></el-icon>
            <span>成员管理</span>
          </RouterLink>
          <RouterLink to="/admin/audit-logs" class="rail-item" active-class="is-active" @click="drawerOpen = false">
            <el-icon :size="16"><Tickets /></el-icon>
            <span>审计日志</span>
          </RouterLink>
        </nav>
        <div class="admin-rail__foot">
          <RouterLink to="/" class="rail-item rail-item--back" @click="drawerOpen = false">
            <el-icon :size="15"><Back /></el-icon>
            <span>返回社区前台</span>
          </RouterLink>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  DataAnalysis,
  Document,
  CollectionTag,
  User,
  Tickets,
  Back,
  Menu,
  SwitchButton,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import UserAvatar from '@/components/UserAvatar.vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const drawerOpen = ref(false)

const pageTitle = computed(() => route.meta?.title || '总编室控制台')

async function handleLogout() {
  await authStore.logout()
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
  background-color: var(--page);
  color: var(--ink-1);
}

.admin-rail {
  width: 232px;
  flex-shrink: 0;
  background: var(--rail);
  color: var(--rail-ink);
  display: flex;
  flex-direction: column;
  padding: 22px 14px;
  position: sticky;
  top: 0;
  height: 100vh;
  border-right: 1px solid var(--rail-border);
}

.admin-drawer-rail {
  height: 100%;
  background: var(--rail);
  color: var(--rail-ink);
  display: flex;
  flex-direction: column;
  padding: 22px 14px;
}

.admin-rail__head {
  padding: 2px 8px 20px;
  border-bottom: 1px solid var(--rail-border);
  margin-bottom: 16px;
}

.admin-brand {
  display: flex;
  flex-direction: column;
  gap: 3px;
  color: var(--rail-ink);
}

.admin-brand__latin {
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: #C5D1C9;
}

.admin-brand__text {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--rail-ink);
}

.admin-rail__nav {
  display: flex;
  flex-direction: column;
  gap: 3px;
  flex: 1;
}

.rail-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--r-sm);
  font-size: 13.5px;
  font-weight: 500;
  color: var(--rail-muted);
  white-space: nowrap;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.rail-item:hover {
  background: rgba(233, 236, 233, 0.06);
  color: var(--rail-ink);
}

.rail-item.is-active {
  background: var(--rail-active-bg);
  color: #F4F6F3;
  box-shadow: inset 2px 0 0 var(--rail-active-border);
}

.admin-rail__foot {
  padding-top: 14px;
  border-top: 1px solid var(--rail-border);
}

.rail-item--back {
  color: var(--rail-muted);
}

.admin-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.admin-topbar {
  height: 62px;
  position: sticky;
  top: 0;
  z-index: var(--z-nav);
  background: rgba(242, 243, 240, 0.94);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--border-strong);
  padding: 0 30px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.admin-topbar__left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.admin-topbar__title {
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.015em;
  color: var(--ink-1);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-topbar__right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.admin-user-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 10px 4px 6px;
  border-radius: var(--r-sm);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
}

.admin-mobile-toggle {
  display: none;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: var(--r-sm);
  border: 1px solid var(--border-strong);
  background: var(--bg);
  color: var(--ink-1);
  cursor: pointer;
}

.admin-content {
  padding: 26px 30px 44px;
  max-width: 1400px;
  width: 100%;
}

@media (max-width: 960px) {
  .admin-rail {
    display: none;
  }
  .admin-mobile-toggle {
    display: inline-flex;
  }
  .admin-topbar {
    padding: 0 16px;
  }
  .admin-content {
    padding: 20px 16px 32px;
  }
  .admin-back-pill,
  .admin-user-chip__name {
    display: none;
  }
}
</style>
