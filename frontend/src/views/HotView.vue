<template>
  <div class="cp-container hot-page">
    <header class="hot-head">
      <div>
        <h1 class="hot-head__title">近 7 天实时热度榜</h1>
        <p class="hot-head__desc">
          综合点赞、收藏、评论与有效浏览的时间衰减热度排行，实时反映社区最受关注的好去处
        </p>
      </div>
      <button type="button" class="cp-btn" :disabled="loading" @click="loadHot">
        <el-icon :size="14"><Refresh /></el-icon>
        <span>刷新榜单</span>
      </button>
    </header>

    <PageState
      v-if="loading || errorMessage || items.length === 0"
      :loading="loading"
      :error="errorMessage"
      :empty="!loading && !errorMessage && items.length === 0"
      :rows="8"
      empty-title="暂无热榜数据"
      empty-desc="近 7 天暂无入榜笔记，去发布一篇探店记录吧"
      @retry="loadHot"
    >
      <template #action>
        <RouterLink to="/publish" class="cp-btn cp-btn--primary">发布探店笔记</RouterLink>
      </template>
    </PageState>

    <ol v-else class="chronicle-list">
      <li
        v-for="(item, index) in items"
        :key="item.id"
        class="chronicle-row"
        @click="router.push(`/notes/${item.id}`)"
      >
        <div class="chronicle-row__rank num-tabular" :class="rankClass(item.rank ?? index + 1)">
          {{ String(item.rank ?? index + 1).padStart(2, '0') }}
        </div>

        <div class="chronicle-row__thumb">
          <img
            v-if="item.coverUrl"
            :src="item.coverUrl"
            :alt="item.title"
            :loading="index < 8 ? 'eager' : 'lazy'"
          />
          <div v-else class="chronicle-row__thumb-fallback">
            <el-icon :size="22"><Picture /></el-icon>
          </div>
        </div>

        <div class="chronicle-row__main">
          <div class="chronicle-row__kicker">
            <span v-if="item.channel?.name" class="chronicle-channel">{{ item.channel.name }}</span>
            <span v-if="item.channel?.name && item.spot" class="chronicle-sep">·</span>
            <span v-if="item.spot" class="chronicle-spot">
              <el-icon :size="12"><Location /></el-icon>
              <span>{{ item.spot }}</span>
            </span>
          </div>
          <h2 class="chronicle-row__title">{{ item.title }}</h2>
          <RouterLink
            v-if="item.author?.id"
            :to="`/users/${item.author.id}`"
            class="chronicle-author"
            @click.stop
          >
            <UserAvatar :src="item.author?.avatarUrl" :name="item.author?.nickname" :size="20" />
            <span>{{ item.author?.nickname || item.author?.username }}</span>
          </RouterLink>
        </div>

        <div class="chronicle-row__stats">
          <div class="chronicle-score">
            <span class="chronicle-score__label">热度分</span>
            <span class="chronicle-score__value num-tabular">{{ formatScore(item.hotScore) }}</span>
          </div>
          <div class="chronicle-metrics">
            <span class="chronicle-metric num-tabular" title="点赞">
              <HeartIcon :filled="Boolean(item.liked)" :size="13" />
              <span>{{ formatCount(item.likeCount) }}</span>
            </span>
            <span class="chronicle-metric num-tabular" title="收藏">
              <el-icon :size="13"><Star /></el-icon>
              <span>{{ formatCount(item.bookmarkCount) }}</span>
            </span>
            <span class="chronicle-metric num-tabular" title="评论">
              <el-icon :size="13"><ChatDotRound /></el-icon>
              <span>{{ formatCount(item.commentCount) }}</span>
            </span>
            <span class="chronicle-metric num-tabular" title="有效浏览">
              <el-icon :size="13"><View /></el-icon>
              <span>{{ formatCount(item.viewCount) }}</span>
            </span>
          </div>
        </div>
      </li>
    </ol>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh, Picture, Location, Star, ChatDotRound, View } from '@element-plus/icons-vue'
import { noteApi } from '@/api'
import { formatCount, formatScore } from '@/utils/format'
import HeartIcon from '@/components/icons/HeartIcon.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import PageState from '@/components/PageState.vue'

const router = useRouter()
const items = ref([])
const loading = ref(true)
const errorMessage = ref('')

function rankClass(rank) {
  if (rank <= 3) return 'is-top'
  return ''
}

async function loadHot() {
  loading.value = true
  errorMessage.value = ''
  try {
    const res = await noteApi.hot(20)
    items.value = res?.items || (Array.isArray(res) ? res : [])
  } catch (err) {
    errorMessage.value = err?.message || '热榜加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(loadHot)
</script>

<style scoped>
.hot-page {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.hot-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding-bottom: 18px;
  border-bottom: 2px solid var(--ink-1);
}

.hot-head__title {
  font-family: var(--font-display);
  font-size: clamp(1.75rem, 2.8vw, 2.35rem);
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.02em;
}

.hot-head__desc {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--ink-3);
}

.chronicle-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.chronicle-row {
  display: grid;
  grid-template-columns: 58px 128px minmax(0, 1fr) auto;
  align-items: center;
  gap: 22px;
  padding: 20px 12px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.chronicle-row:hover {
  background: var(--bg);
  border-bottom-color: var(--ink-1);
}

.chronicle-row__rank {
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 700;
  line-height: 1;
  color: var(--ink-3);
  letter-spacing: -0.02em;
}

.chronicle-row__rank.is-top {
  color: var(--accent);
}

.chronicle-row__thumb {
  width: 128px;
  height: 92px;
  border-radius: var(--r);
  overflow: hidden;
  background: var(--panel-2);
}

.chronicle-row__thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.45s cubic-bezier(0.16, 1, 0.3, 1);
}

.chronicle-row:hover .chronicle-row__thumb img {
  transform: scale(1.03);
}

.chronicle-row__thumb-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-3);
}

.chronicle-row__main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.chronicle-row__kicker {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 12px;
  color: var(--ink-3);
}

.chronicle-channel {
  color: var(--accent);
  font-weight: 600;
}

.chronicle-sep {
  color: var(--border-strong);
}

.chronicle-spot {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.chronicle-row__title {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  line-height: 1.38;
  color: var(--ink-1);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.chronicle-row:hover .chronicle-row__title {
  color: var(--accent);
}

.chronicle-author {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  font-size: 12.5px;
  color: var(--ink-2);
}

.chronicle-author:hover {
  color: var(--ink-1);
}

.chronicle-row__stats {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  flex-shrink: 0;
}

.chronicle-score {
  display: inline-flex;
  align-items: baseline;
  gap: 7px;
  padding: 3px 10px;
  border: 1px solid var(--border-strong);
  background: var(--bg);
}

.chronicle-score__label {
  font-size: 11.5px;
  color: var(--ink-3);
  font-weight: 500;
}

.chronicle-score__value {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--accent);
}

.chronicle-metrics {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--ink-3);
}

.chronicle-metric {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

@media (max-width: 768px) {
  .chronicle-row {
    grid-template-columns: 36px 92px minmax(0, 1fr);
    gap: 12px;
    padding: 16px 4px;
  }
  .chronicle-row__rank {
    font-size: 20px;
  }
  .chronicle-row__thumb {
    width: 92px;
    height: 70px;
  }
  .chronicle-row__title {
    font-size: 15.5px;
  }
  .chronicle-row__stats {
    grid-column: 1 / -1;
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    padding-top: 8px;
  }
}
</style>
