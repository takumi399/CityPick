<template>
  <div class="community-shell">
    <header class="masthead">
      <div class="masthead__top-rule"></div>
      <div class="cp-container masthead__inner">
        <div class="masthead__left">
          <RouterLink to="/" class="brand-mark" aria-label="CityPick 城觅首页">
            <span class="brand-mark__latin">CITYPICK</span>
            <span class="brand-mark__sep" aria-hidden="true"></span>
            <span class="brand-mark__cn">城觅</span>
          </RouterLink>

          <nav class="main-nav" aria-label="社区主导航">
            <RouterLink to="/" class="main-nav__link" exact-active-class="is-active">
              <span>发现志</span>
            </RouterLink>
            <RouterLink to="/following" class="main-nav__link" active-class="is-active">
              <span>关注录</span>
            </RouterLink>
            <RouterLink to="/hot" class="main-nav__link" active-class="is-active">
              <span>热度榜</span>
            </RouterLink>
          </nav>
        </div>

        <div class="masthead__right">
          <RouterLink to="/publish" class="cp-btn cp-btn--primary nav-publish-btn">
            <el-icon :size="14"><EditPen /></el-icon>
            <span>撰写笔记</span>
          </RouterLink>

          <template v-if="authStore.isAuthenticated">
            <RouterLink
              v-if="authStore.isAdmin"
              to="/admin/overview"
              class="cp-btn nav-admin-btn"
            >
              <el-icon :size="14"><Setting /></el-icon>
              <span>总编室</span>
            </RouterLink>

            <el-dropdown trigger="click" @command="handleUserCommand">
              <button type="button" class="user-strip" aria-label="成员菜单">
                <UserAvatar :src="authStore.user?.avatarUrl" :name="authStore.user?.nickname || authStore.user?.username" :size="26" />
                <span class="user-strip__name">{{ authStore.user?.nickname || authStore.user?.username }}</span>
                <el-icon :size="12" class="user-strip__arrow"><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">
                    <el-icon><User /></el-icon>
                    <span>个人主页</span>
                  </el-dropdown-item>
                  <el-dropdown-item command="publish">
                    <el-icon><EditPen /></el-icon>
                    <span>发布笔记</span>
                  </el-dropdown-item>
                  <el-dropdown-item v-if="authStore.isAdmin" command="admin">
                    <el-icon><Setting /></el-icon>
                    <span>总编室控制台</span>
                  </el-dropdown-item>
                  <el-dropdown-item divided command="logout">
                    <el-icon><SwitchButton /></el-icon>
                    <span>退出登录</span>
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>

          <RouterLink v-else to="/login" class="cp-btn nav-login-btn">
            <span>登录</span>
          </RouterLink>

          <button
            type="button"
            class="mobile-menu-btn"
            aria-label="展开导航菜单"
            @click="mobileMenuOpen = true"
          >
            <el-icon :size="19"><Menu /></el-icon>
          </button>
        </div>
      </div>
    </header>

    <main class="community-main">
      <RouterView />
    </main>

    <footer class="colophon">
      <div class="cp-container colophon__inner">
        <span class="colophon__brand">CITYPICK · 城觅城市空间志</span>
        <span class="colophon__note">真实街巷记录 · 双端同源权限 · Redis 缓存与写扩散架构</span>
      </div>
    </footer>

    <el-drawer
      v-model="mobileMenuOpen"
      direction="rtl"
      size="270px"
      title="CITYPICK · 城觅"
      :with-header="true"
    >
      <div class="drawer-nav">
        <RouterLink to="/" class="drawer-nav__item" @click="mobileMenuOpen = false">
          <el-icon><Compass /></el-icon>
          <span>发现志</span>
        </RouterLink>
        <RouterLink to="/following" class="drawer-nav__item" @click="mobileMenuOpen = false">
          <el-icon><User /></el-icon>
          <span>关注录</span>
        </RouterLink>
        <RouterLink to="/hot" class="drawer-nav__item" @click="mobileMenuOpen = false">
          <el-icon><TrendCharts /></el-icon>
          <span>7 日热度榜</span>
        </RouterLink>
        <RouterLink to="/publish" class="drawer-nav__item" @click="mobileMenuOpen = false">
          <el-icon><EditPen /></el-icon>
          <span>撰写笔记</span>
        </RouterLink>
        <template v-if="authStore.isAuthenticated">
          <RouterLink
            :to="`/users/${authStore.userId}`"
            class="drawer-nav__item"
            @click="mobileMenuOpen = false"
          >
            <el-icon><User /></el-icon>
            <span>个人主页</span>
          </RouterLink>
          <RouterLink
            v-if="authStore.isAdmin"
            to="/admin/overview"
            class="drawer-nav__item"
            @click="mobileMenuOpen = false"
          >
            <el-icon><Setting /></el-icon>
            <span>总编室控制台</span>
          </RouterLink>
          <button type="button" class="drawer-nav__item drawer-nav__logout" @click="handleDrawerLogout">
            <el-icon><SwitchButton /></el-icon>
            <span>退出登录</span>
          </button>
        </template>
        <RouterLink v-else to="/login" class="drawer-nav__item" @click="mobileMenuOpen = false">
          <el-icon><User /></el-icon>
          <span>登录 / 注册</span>
        </RouterLink>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Compass,
  User,
  TrendCharts,
  EditPen,
  Setting,
  SwitchButton,
  ArrowDown,
  Menu,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import UserAvatar from '@/components/UserAvatar.vue'

const router = useRouter()
const authStore = useAuthStore()
const mobileMenuOpen = ref(false)

async function handleUserCommand(cmd) {
  if (cmd === 'profile') {
    router.push(`/users/${authStore.userId}`)
  } else if (cmd === 'publish') {
    router.push('/publish')
  } else if (cmd === 'admin') {
    router.push('/admin/overview')
  } else if (cmd === 'logout') {
    await authStore.logout()
    ElMessage.success('已退出登录')
    router.push('/')
  }
}

async function handleDrawerLogout() {
  mobileMenuOpen.value = false
  await authStore.logout()
  ElMessage.success('已退出登录')
  router.push('/')
}
</script>

<style scoped>
.community-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background-color: var(--page);
  color: var(--ink-1);
}

.masthead {
  position: sticky;
  top: 0;
  z-index: var(--z-nav);
  background: rgba(242, 243, 240, 0.94);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--border-strong);
}

.masthead__top-rule {
  height: 2px;
  background: var(--ink-1);
}

.masthead__inner {
  height: calc(var(--nav-h) - 2px);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
}

.masthead__left {
  display: flex;
  align-items: center;
  gap: 36px;
  min-width: 0;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  white-space: nowrap;
}

.brand-mark__latin {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--ink-1);
}

.brand-mark__sep {
  width: 1px;
  height: 15px;
  background: var(--border-strong);
}

.brand-mark__cn {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--accent);
}

.main-nav {
  display: flex;
  align-items: center;
  gap: 24px;
  height: 100%;
}

.main-nav__link {
  position: relative;
  display: inline-flex;
  align-items: center;
  height: calc(var(--nav-h) - 2px);
  padding: 0 2px;
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0.04em;
  color: var(--ink-3);
  white-space: nowrap;
  transition: color 0.18s ease;
}

.main-nav__link:hover {
  color: var(--ink-1);
}

.main-nav__link.is-active {
  color: var(--ink-1);
  font-weight: 600;
}

.main-nav__link.is-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  background: var(--accent);
}

.masthead__right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.user-strip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 10px 4px 5px;
  border-radius: var(--r-sm);
  border: 1px solid var(--border-strong);
  background: var(--bg);
  color: var(--ink-1);
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.user-strip:hover {
  background: var(--panel-2);
  border-color: var(--ink-1);
}

.user-strip__name {
  max-width: 96px;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 13px;
  font-weight: 500;
}

.user-strip__arrow {
  color: var(--ink-3);
}

.mobile-menu-btn {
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

.community-main {
  flex: 1;
  padding: 30px 0 64px;
}

.colophon {
  border-top: 1px solid var(--border-strong);
  background: var(--page);
  padding: 20px 0;
}

.colophon__inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.colophon__brand {
  font-family: var(--font-display);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--ink-1);
}

.colophon__note {
  font-size: 12px;
  color: var(--ink-3);
}

.drawer-nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.drawer-nav__item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 10px;
  border-bottom: 1px solid var(--border);
  color: var(--ink-1);
  font-size: 14.5px;
  font-weight: 500;
  border-left: none;
  border-right: none;
  border-top: none;
  background: transparent;
  width: 100%;
  text-align: left;
  cursor: pointer;
  white-space: nowrap;
}

.drawer-nav__item:hover {
  background: var(--panel-2);
}

.drawer-nav__logout {
  color: var(--danger);
  border-bottom: none;
  margin-top: 8px;
}

@media (max-width: 960px) {
  .nav-admin-btn {
    display: none;
  }
}

@media (max-width: 768px) {
  .main-nav {
    display: none;
  }
  .masthead__left {
    gap: 14px;
  }
  .brand-mark__latin {
    font-size: 15px;
    letter-spacing: 0.08em;
  }
  .brand-mark__cn {
    font-size: 14px;
  }
  .nav-publish-btn {
    padding: 7px 11px;
  }
  .user-strip__name,
  .user-strip__arrow {
    display: none;
  }
  .user-strip {
    padding: 3px;
  }
  .mobile-menu-btn {
    display: inline-flex;
  }
  .community-main {
    padding: 20px 0 44px;
  }
}
</style>
