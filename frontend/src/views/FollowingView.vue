<template>
  <div class="cp-container following-page">
    <header class="page-head">
      <div>
        <h1 class="page-head__title">关注创作者收录</h1>
        <p class="page-head__desc">按发布时间整理你订阅的城市观察者最新探店记录</p>
      </div>
    </header>

    <section v-if="!authStore.isAuthenticated" class="login-guide-panel">
      <div class="login-guide-panel__icon">
        <el-icon :size="28"><User /></el-icon>
      </div>
      <h2 class="login-guide-panel__title">登录后查阅你的订阅关注录</h2>
      <p class="login-guide-panel__desc">
        关注喜欢的城市记录者，实时收看他们新发现的咖啡馆、书店与街角好去处。
      </p>
      <div class="login-guide-panel__actions">
        <RouterLink
          :to="{ path: '/login', query: { redirect: '/following' } }"
          class="cp-btn cp-btn--primary"
        >
          立即登录
        </RouterLink>
        <RouterLink to="/" class="cp-btn">先去发现志浏览</RouterLink>
      </div>
    </section>

    <template v-else>
      <PageState
        v-if="initialLoading || errorMessage || notes.length === 0"
        :loading="initialLoading"
        :error="errorMessage"
        :empty="!initialLoading && !errorMessage && notes.length === 0"
        variant="cards"
        :skeleton-count="6"
        empty-title="你的关注录暂时还是空的"
        empty-desc="去发现志找找志同道合的城市观察者并关注他们吧"
        @retry="loadFollowing(true)"
      >
        <template #action>
          <RouterLink to="/" class="cp-btn cp-btn--primary">前往发现志</RouterLink>
        </template>
      </PageState>

      <template v-else>
        <section class="editorial-grid" aria-label="关注流笔记列表">
          <NoteCard
            v-for="note in notes"
            :key="note.id"
            :note="note"
            @toggle-like="handleToggleLike"
          />
        </section>

        <div class="load-more-wrap">
          <button
            v-if="hasMore"
            type="button"
            class="cp-btn load-more-btn"
            :disabled="loadingMore"
            @click="loadFollowing(false)"
          >
            <span>{{ loadingMore ? '正在翻阅更多...' : '加载更多动态' }}</span>
          </button>
          <p v-else class="load-more-end">已呈现全部关注记录</p>
        </div>
      </template>
    </template>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { User } from '@element-plus/icons-vue'
import { noteApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import NoteCard from '@/components/NoteCard.vue'
import PageState from '@/components/PageState.vue'

const authStore = useAuthStore()

const notes = ref([])
const nextCursor = ref(null)
const hasMore = ref(false)
const initialLoading = ref(false)
const loadingMore = ref(false)
const errorMessage = ref('')

async function loadFollowing(reset = false) {
  if (!authStore.isAuthenticated) return
  if (reset) {
    initialLoading.value = true
    errorMessage.value = ''
    nextCursor.value = null
  } else {
    if (loadingMore.value || !hasMore.value) return
    loadingMore.value = true
  }

  try {
    const params = { limit: 12 }
    if (!reset && nextCursor.value) params.cursor = nextCursor.value
    const res = await noteApi.following(params)
    const list = res?.items || []
    notes.value = reset ? list : [...notes.value, ...list]
    nextCursor.value = res?.nextCursor || null
    hasMore.value = Boolean(res?.hasMore)
  } catch (err) {
    if (reset) {
      errorMessage.value = err?.message || '加载关注流失败'
    }
  } finally {
    initialLoading.value = false
    loadingMore.value = false
  }
}

async function handleToggleLike(note) {
  const targetLiked = !note.liked
  try {
    const res = targetLiked ? await noteApi.like(note.id) : await noteApi.unlike(note.id)
    note.liked = res?.liked ?? targetLiked
    if (typeof res?.likeCount === 'number') {
      note.likeCount = res.likeCount
    }
  } catch {
    // handled globally
  }
}

watch(
  () => authStore.isAuthenticated,
  (authed) => {
    if (authed) {
      loadFollowing(true)
    } else {
      notes.value = []
      nextCursor.value = null
      hasMore.value = false
    }
  }
)

onMounted(() => {
  if (authStore.isAuthenticated) {
    loadFollowing(true)
  }
})
</script>

<style scoped>
.following-page {
  display: flex;
  flex-direction: column;
  gap: 26px;
}

.page-head {
  padding-bottom: 18px;
  border-bottom: 2px solid var(--ink-1);
}

.page-head__title {
  font-family: var(--font-display);
  font-size: clamp(1.75rem, 2.8vw, 2.35rem);
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.02em;
}

.page-head__desc {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--ink-3);
}

.login-guide-panel {
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
  padding: 58px 24px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.login-guide-panel__icon {
  width: 56px;
  height: 56px;
  border: 1px solid var(--border-strong);
  background: var(--page);
  color: var(--accent);
  display: flex;
  align-items: center;
  justify-content: center;
}

.login-guide-panel__title {
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 700;
}

.login-guide-panel__desc {
  font-size: 14px;
  color: var(--ink-3);
  max-width: 440px;
}

.login-guide-panel__actions {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  justify-content: center;
}

.editorial-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 32px 28px;
}

@media (max-width: 1024px) {
  .editorial-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px 20px;
  }
}

@media (max-width: 520px) {
  .editorial-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 22px;
  }
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

.load-more-btn {
  min-width: 190px;
}

.load-more-end {
  font-size: 12.5px;
  color: var(--ink-3);
}
</style>
