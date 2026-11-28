<template>
  <div class="cp-container discover-page">
    <section class="issue-header">
      <div class="issue-header__top">
        <div class="issue-title-block">
          <h1 class="issue-title">城市好去处志</h1>
          <p class="issue-subtitle">收录街头巷尾的独立咖啡馆、静谧书店、城市公园与深夜食味实录</p>
        </div>

        <form class="issue-search" @submit.prevent="applySearch">
          <div class="underline-search">
            <el-icon :size="15" class="underline-search__icon"><Search /></el-icon>
            <input
              v-model.trim="keywordInput"
              type="search"
              class="underline-search__input"
              placeholder="检索标题、正文、地点或标签"
              aria-label="搜索探店笔记"
            />
            <button
              v-if="keywordInput"
              type="button"
              class="underline-search__clear"
              aria-label="清空搜索词"
              @click="clearKeyword"
            >
              <el-icon :size="13"><Close /></el-icon>
            </button>
          </div>
          <button type="submit" class="cp-btn cp-btn--primary search-submit">检索</button>
        </form>
      </div>

      <nav class="channel-index" role="tablist" aria-label="频道筛选">
        <button
          type="button"
          class="channel-index__item"
          :class="{ 'is-active': selectedChannelId === null }"
          @click="selectChannel(null)"
        >
          全部刊载
        </button>
        <button
          v-for="ch in metaStore.channels"
          :key="ch.id"
          type="button"
          class="channel-index__item"
          :class="{ 'is-active': selectedChannelId === ch.id }"
          @click="selectChannel(ch.id)"
        >
          {{ ch.name }}
        </button>
      </nav>

      <div v-if="metaStore.hotTags.length" class="tag-index" aria-label="热门标签筛选">
        <span class="tag-index__label">主题索引</span>
        <div class="tag-index__list">
          <button
            v-for="tag in metaStore.hotTags"
            :key="tag.id || tag.name"
            type="button"
            class="tag-link"
            :class="{ 'is-active': selectedTag === tag.name }"
            @click="toggleTag(tag.name)"
          >
            #{{ tag.name }}
          </button>
        </div>
        <button
          v-if="hasActiveFilters"
          type="button"
          class="reset-filter-btn"
          @click="resetAllFilters"
        >
          重置筛选
        </button>
      </div>
    </section>

    <PageState
      v-if="initialLoading || errorMessage || notes.length === 0"
      :loading="initialLoading"
      :error="errorMessage"
      :empty="!initialLoading && !errorMessage && notes.length === 0"
      variant="cards"
      :skeleton-count="6"
      empty-title="暂未检索到匹配的探店笔记"
      empty-desc="试试更换频道、取消主题标签过滤，或换个关键词重新浏览"
      @retry="loadFeed(true)"
    >
      <template #action>
        <div class="empty-actions">
          <button v-if="hasActiveFilters" type="button" class="cp-btn" @click="resetAllFilters">
            浏览全部笔记
          </button>
          <RouterLink to="/publish" class="cp-btn cp-btn--primary">撰写一篇笔记</RouterLink>
        </div>
      </template>
    </PageState>

    <template v-else>
      <section v-if="leadNote" class="lead-feature-section" aria-label="封面特辑">
        <NoteCard
          :note="leadNote"
          variant="lead"
          :eager="true"
          @toggle-like="handleToggleLike"
        />
      </section>

      <section v-if="gridNotes.length" class="editorial-grid" aria-label="发现流笔记列表">
        <NoteCard
          v-for="(note, idx) in gridNotes"
          :key="note.id"
          :note="note"
          :eager="idx < 6"
          @toggle-like="handleToggleLike"
        />
      </section>

      <div class="load-more-wrap">
        <button
          v-if="hasMore"
          type="button"
          class="cp-btn load-more-btn"
          :disabled="loadingMore"
          @click="loadFeed(false)"
        >
          <span>{{ loadingMore ? '正在翻阅更多...' : '继续加载更多记录' }}</span>
        </button>
        <p v-else class="load-more-end">本期所选范围内的记录已全部呈现</p>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search, Close } from '@element-plus/icons-vue'
import { noteApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import NoteCard from '@/components/NoteCard.vue'
import PageState from '@/components/PageState.vue'

const router = useRouter()
const authStore = useAuthStore()
const metaStore = useMetaStore()

const selectedChannelId = ref(null)
const selectedTag = ref('')
const keywordInput = ref('')
const activeKeyword = ref('')

const notes = ref([])
const nextCursor = ref(null)
const hasMore = ref(false)
const initialLoading = ref(true)
const loadingMore = ref(false)
const errorMessage = ref('')

const hasActiveFilters = computed(
  () => selectedChannelId.value !== null || Boolean(selectedTag.value) || Boolean(activeKeyword.value)
)

const leadNote = computed(() => {
  if (hasActiveFilters.value || notes.value.length === 0) return null
  return notes.value[0]
})

const gridNotes = computed(() => {
  if (leadNote.value) {
    return notes.value.slice(1)
  }
  return notes.value
})

async function loadFeed(reset = false) {
  if (reset) {
    initialLoading.value = true
    errorMessage.value = ''
    nextCursor.value = null
  } else {
    if (loadingMore.value || !hasMore.value) return
    loadingMore.value = true
  }

  try {
    const params = {
      limit: 12,
    }
    if (selectedChannelId.value !== null) params.channelId = selectedChannelId.value
    if (selectedTag.value) params.tag = selectedTag.value
    if (activeKeyword.value) params.keyword = activeKeyword.value
    if (!reset && nextCursor.value) params.cursor = nextCursor.value

    const res = await noteApi.discover(params)
    const list = res?.items || []
    notes.value = reset ? list : [...notes.value, ...list]
    nextCursor.value = res?.nextCursor || null
    hasMore.value = Boolean(res?.hasMore)
  } catch (err) {
    if (reset) {
      errorMessage.value = err?.message || '加载发现流失败'
    }
  } finally {
    initialLoading.value = false
    loadingMore.value = false
  }
}

function selectChannel(id) {
  if (selectedChannelId.value === id) return
  selectedChannelId.value = id
  loadFeed(true)
}

function toggleTag(name) {
  selectedTag.value = selectedTag.value === name ? '' : name
  loadFeed(true)
}

function applySearch() {
  activeKeyword.value = keywordInput.value
  loadFeed(true)
}

function clearKeyword() {
  keywordInput.value = ''
  if (activeKeyword.value) {
    activeKeyword.value = ''
    loadFeed(true)
  }
}

function resetAllFilters() {
  selectedChannelId.value = null
  selectedTag.value = ''
  keywordInput.value = ''
  activeKeyword.value = ''
  loadFeed(true)
}

async function handleToggleLike(note) {
  if (!authStore.isAuthenticated) {
    ElMessage.info('登录后即可点赞心仪的探店笔记')
    router.push({ path: '/login', query: { redirect: '/' } })
    return
  }
  const targetLiked = !note.liked
  try {
    const res = targetLiked ? await noteApi.like(note.id) : await noteApi.unlike(note.id)
    note.liked = res?.liked ?? targetLiked
    if (typeof res?.likeCount === 'number') {
      note.likeCount = res.likeCount
    }
  } catch {
    // 全局拦截器已处理错误提示
  }
}

onMounted(async () => {
  await Promise.allSettled([metaStore.fetchChannels(), metaStore.fetchHotTags(15)])
  await loadFeed(true)
})
</script>

<style scoped>
.discover-page {
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.issue-header {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.issue-header__top {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}

.issue-title-block {
  min-width: 0;
  flex: 1;
}

.issue-title {
  font-family: var(--font-display);
  font-size: clamp(2rem, 3.2vw, 2.85rem);
  font-weight: 700;
  line-height: 1.12;
  letter-spacing: -0.025em;
  color: var(--ink-1);
}

.issue-subtitle {
  margin-top: 8px;
  font-size: 14px;
  color: var(--ink-3);
  max-width: 580px;
}

.issue-search {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  max-width: 400px;
}

.underline-search {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  border-bottom: 1.5px solid var(--border-strong);
  transition: border-color 0.18s ease;
}

.underline-search:focus-within {
  border-bottom-color: var(--accent);
}

.underline-search__icon {
  color: var(--ink-3);
  flex-shrink: 0;
}

.underline-search__input {
  flex: 1;
  min-width: 0;
  border: none;
  background: transparent;
  outline: none;
  font-size: 13.5px;
  color: var(--ink-1);
}

.underline-search__input::placeholder {
  color: var(--ink-3);
}

.underline-search__clear {
  border: none;
  background: transparent;
  color: var(--ink-3);
  width: 24px;
  height: 24px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

.underline-search__clear:hover {
  color: var(--ink-1);
}

.search-submit {
  height: 38px;
  padding: 0 18px;
}

.channel-index {
  display: flex;
  align-items: center;
  gap: 24px;
  flex-wrap: wrap;
  border-top: 1px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  padding: 12px 0;
}

.channel-index__item {
  position: relative;
  border: none;
  background: transparent;
  padding: 4px 0;
  font-size: 13.5px;
  font-weight: 500;
  letter-spacing: 0.03em;
  color: var(--ink-3);
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.16s ease;
}

.channel-index__item:hover {
  color: var(--ink-1);
}

.channel-index__item.is-active {
  color: var(--accent);
  font-weight: 700;
}

.channel-index__item.is-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -13px;
  height: 2px;
  background: var(--accent);
}

.tag-index {
  display: flex;
  align-items: baseline;
  gap: 14px;
  flex-wrap: wrap;
}

.tag-index__label {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--ink-3);
  white-space: nowrap;
}

.tag-index__list {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  flex: 1;
  min-width: 0;
}

.tag-link {
  border: none;
  background: transparent;
  padding: 2px 0;
  font-size: 12.5px;
  color: var(--ink-2);
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.15s ease;
}

.tag-link:hover {
  color: var(--ink-1);
}

.tag-link.is-active {
  color: var(--accent);
  font-weight: 600;
  text-decoration: underline;
  text-underline-offset: 4px;
}

.reset-filter-btn {
  border: none;
  background: transparent;
  padding: 2px 0;
  color: var(--accent-2);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.lead-feature-section {
  width: 100%;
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

@media (max-width: 768px) {
  .discover-page {
    gap: 20px;
  }
  .issue-search {
    max-width: 100%;
  }
  .channel-index {
    gap: 14px 18px;
  }
  .channel-index__item.is-active::after {
    bottom: -4px;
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
  min-width: 210px;
}

.load-more-end {
  font-size: 12.5px;
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.empty-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: center;
}
</style>
