<template>
  <div class="cp-container login-page">
    <div class="editorial-folio">
      <aside class="folio-cover" aria-label="刊物引言">
        <div class="folio-cover__top">
          <span class="folio-cover__mark">CITYPICK · 城觅</span>
          <h2 class="folio-cover__headline">把城市的真实角落，写成一本常读常新的空间志。</h2>
          <p class="folio-cover__copy">
            收录隐匿街巷的独立咖啡、独立书店、城市公园与深夜食味，保留每一次抵达后的客观记录。
          </p>
        </div>
        <div class="folio-cover__meta">
          <span>双端同源 · 实时热榜 · 订阅关注流</span>
        </div>
      </aside>

      <section class="folio-form-pane">
        <div class="folio-form-pane__head">
          <h1 class="folio-form-pane__title">{{ mode === 'login' ? '欢迎回到城觅' : '注册成为社区成员' }}</h1>
          <p class="folio-form-pane__desc">
            {{
              mode === 'login'
                ? '登录你的社区账号，记录城市角落、收藏好去处并参与评论互动'
                : '注册成为社区成员，发布你的第一篇本地探店笔记'
            }}
          </p>
        </div>

        <div class="mode-tabs" role="tablist">
          <button
            type="button"
            class="mode-tab"
            :class="{ 'is-active': mode === 'login' }"
            @click="switchMode('login')"
          >
            成员登录
          </button>
          <button
            type="button"
            class="mode-tab"
            :class="{ 'is-active': mode === 'register' }"
            @click="switchMode('register')"
          >
            注册新成员
          </button>
        </div>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="auth-form"
          @submit.prevent="handleSubmit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model.trim="form.username"
              placeholder="请输入 3~32 位用户名（字母/数字/下划线）"
              size="large"
              autocomplete="username"
            />
          </el-form-item>

          <el-form-item v-if="mode === 'register'" label="成员昵称" prop="nickname">
            <el-input
              v-model.trim="form.nickname"
              placeholder="希望社区如何称呼你（1~32 字）"
              size="large"
            />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入 6~64 位登录密码"
              size="large"
              autocomplete="current-password"
            />
          </el-form-item>

          <button type="submit" class="cp-btn cp-btn--primary submit-btn" :disabled="submitting">
            {{ submitting ? '处理中...' : mode === 'login' ? '立即登录' : '注册并登录' }}
          </button>
        </el-form>

        <div class="demo-panel">
          <div class="demo-panel__header">
            <el-icon :size="14"><Key /></el-icon>
            <span>快速体验 · 一键填充演示账号</span>
          </div>
          <div class="demo-panel__btns">
            <button
              type="button"
              class="demo-chip"
              @click="fillDemo('admin', 'admin123')"
            >
              <span class="demo-chip__role">管理员</span>
              <span class="demo-chip__acc">admin / admin123</span>
            </button>
            <button
              type="button"
              class="demo-chip"
              @click="fillDemo('linxi', 'city1234')"
            >
              <span class="demo-chip__role">创作者</span>
              <span class="demo-chip__acc">linxi / city1234</span>
            </button>
            <button
              type="button"
              class="demo-chip"
              @click="fillDemo('chengmo', 'city1234')"
            >
              <span class="demo-chip__role">创作者</span>
              <span class="demo-chip__acc">chengmo / city1234</span>
            </button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Key } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const mode = ref('login')
const submitting = ref(false)
const formRef = ref(null)

const form = reactive({
  username: '',
  nickname: '',
  password: '',
})

const rules = computed(() => ({
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '用户名长度需在 3 到 32 个字符之间', trigger: 'blur' },
    ...(mode.value === 'register'
      ? [{ pattern: /^[a-zA-Z0-9_]+$/, message: '用户名仅支持字母、数字和下划线', trigger: 'blur' }]
      : []),
  ],
  nickname:
    mode.value === 'register'
      ? [
          { required: true, message: '请输入成员昵称', trigger: 'blur' },
          { min: 1, max: 32, message: '昵称长度不能超过 32 个字符', trigger: 'blur' },
        ]
      : [],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6 到 64 个字符之间', trigger: 'blur' },
  ],
}))

function switchMode(next) {
  mode.value = next
  formRef.value?.clearValidate()
}

function fillDemo(username, password) {
  mode.value = 'login'
  form.username = username
  form.password = password
  formRef.value?.clearValidate()
  ElMessage.success(`已填充演示账号 ${username}，点击「立即登录」即可进入`)
}

async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (mode.value === 'login') {
      await authStore.login({
        username: form.username,
        password: form.password,
      })
      ElMessage.success('登录成功')
    } else {
      await authStore.register({
        username: form.username,
        nickname: form.nickname,
        password: form.password,
      })
      ElMessage.success('注册成功，已自动登录')
    }

    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect) {
      router.push(redirect)
    } else if (authStore.isAdmin) {
      router.push('/admin/overview')
    } else {
      router.push('/')
    }
  } catch {
    // 全局拦截器已给出清晰错误提示
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.login-page {
  display: flex;
  justify-content: center;
  padding-top: 20px;
  padding-bottom: 40px;
}

.editorial-folio {
  width: 100%;
  max-width: 920px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.05fr);
  border: 1px solid var(--border-strong);
  background: var(--bg);
}

.folio-cover {
  background: #0E1714;
  color: #E9ECE9;
  padding: 40px 34px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 32px;
}

.folio-cover__mark {
  display: inline-block;
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: #C5D1C9;
  padding-bottom: 14px;
  border-bottom: 1px solid rgba(233, 236, 233, 0.18);
}

.folio-cover__headline {
  margin-top: 28px;
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  line-height: 1.38;
  color: #F4F6F3;
}

.folio-cover__copy {
  margin-top: 16px;
  font-size: 13.5px;
  line-height: 1.75;
  color: #A5B2AC;
}

.folio-cover__meta {
  font-size: 12px;
  letter-spacing: 0.04em;
  color: #889690;
  padding-top: 16px;
  border-top: 1px solid rgba(233, 236, 233, 0.14);
}

.folio-form-pane {
  padding: 36px 34px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.folio-form-pane__title {
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ink-1);
}

.folio-form-pane__desc {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--ink-3);
  line-height: 1.55;
}

.mode-tabs {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border-bottom: 1px solid var(--border-strong);
}

.mode-tab {
  position: relative;
  border: none;
  background: transparent;
  padding: 10px 12px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ink-3);
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.16s ease;
}

.mode-tab.is-active {
  color: var(--accent);
  font-weight: 700;
}

.mode-tab.is-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  background: var(--accent);
}

.auth-form {
  display: flex;
  flex-direction: column;
}

.submit-btn {
  width: 100%;
  height: 42px;
  font-size: 14px;
  margin-top: 6px;
}

.demo-panel {
  padding-top: 16px;
  border-top: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.demo-panel__header {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.03em;
  color: var(--ink-3);
}

.demo-panel__btns {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.demo-chip {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px;
  border: 1px solid var(--border-strong);
  background: var(--page);
  color: var(--ink-1);
  cursor: pointer;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.demo-chip:hover {
  background: var(--panel-2);
  border-color: var(--ink-1);
}

.demo-chip__role {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--accent);
}

.demo-chip__acc {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--ink-2);
}

@media (max-width: 800px) {
  .editorial-folio {
    grid-template-columns: minmax(0, 1fr);
  }
  .folio-cover {
    padding: 26px 22px;
  }
  .folio-cover__headline {
    margin-top: 14px;
    font-size: 21px;
  }
  .folio-form-pane {
    padding: 26px 20px;
  }
}
</style>
