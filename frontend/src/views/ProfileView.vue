<template>
  <div class="cp-container profile-page">
    <PageState
      v-if="profileLoading || profileError || !profile"
      :loading="profileLoading"
      :error="profileError"
      :empty="!profileLoading && !profileError && !profile"
      :rows="6"
      empty-title="未找到该成员"
      @retry="loadProfile"
    />

    <template v-else>
      <section class="profile-masthead">
        <div class="profile-masthead__main">
          <UserAvatar
            :src="profile.user?.avatarUrl"
            :name="profile.user?.nickname || profile.user?.username"
            :size="74"
          />

          <div class="profile-masthead__info">
            <div class="profile-name-row">
              <h1 class="profile-name">{{ profile.user?.nickname || profile.user?.username }}</h1>
              <span v-if="profile.user?.role === 'ADMIN'" class="role-badge">总编室</span>
            </div>
            <p class="profile-handle">@{{ profile.user?.username }}</p>
            <p class="profile-bio">{{ profile.user?.bio || '这个人很低调，正在探索城市里的下一家好去处。' }}</p>

            <div class="profile-stats">
              <div class="profile-stat">
                <span class="profile-stat__num num-tabular">{{ profile.publishedNoteCount ?? 0 }}</span>
                <span class="profile-stat__label">已刊笔记</span>
              </div>
              <div class="profile-stat">
                <span class="profile-stat__num num-tabular">{{ profile.receivedLikeCount ?? 0 }}</span>
                <span class="profile-stat__label">累计获赞</span>
              </div>
              <button type="button" class="profile-stat profile-stat--btn" @click="openFollowModal('following')">
                <span class="profile-stat__num num-tabular">{{ profile.followingCount ?? 0 }}</span>
                <span class="profile-stat__label">关注</span>
              </button>
              <button type="button" class="profile-stat profile-stat--btn" @click="openFollowModal('followers')">
                <span class="profile-stat__num num-tabular">{{ profile.followerCount ?? 0 }}</span>
                <span class="profile-stat__label">粉丝</span>
              </button>
            </div>

            <button
              v-if="!isSelf && authStore.isAuthenticated && (profile.mutualFollowingCount || 0) > 0"
              type="button"
              class="mutual-strip"
              @click="openFollowModal('mutual')"
            >
              <span class="mutual-avatars">
                <UserAvatar
                  v-for="mu in profile.mutualFollowingPreview || []"
                  :key="mu.id"
                  :src="mu.avatarUrl"
                  :name="mu.nickname || mu.username"
                  :size="22"
                />
              </span>
              <span>
                你们共同关注了
                <strong class="num-tabular">{{ profile.mutualFollowingCount }}</strong>
                位创作者
              </span>
            </button>
          </div>
        </div>

        <div class="profile-masthead__actions">
          <RouterLink v-if="isSelf" to="/publish" class="cp-btn cp-btn--primary">
            <el-icon :size="14"><EditPen /></el-icon>
            <span>撰写新笔记</span>
          </RouterLink>
          <button
            v-else
            type="button"
            class="cp-btn"
            :class="profile.followedByMe ? '' : 'cp-btn--primary'"
            :disabled="followPending"
            @click="handleToggleFollow"
          >
            <span>{{ profile.followedByMe ? '已关注' : '关注成员' }}</span>
          </button>
        </div>
      </section>

      <section class="profile-tabs-bar" role="tablist" aria-label="成员内容分类">
        <button
          v-for="tab in visibleTabs"
          :key="tab.key"
          type="button"
          class="profile-tab"
          :class="{ 'is-active': activeTab === tab.key }"
          @click="switchTab(tab.key)"
        >
          {{ tab.label }}
        </button>
      </section>

      <PageState
        v-if="notesLoading || notesError || notes.length === 0"
        :loading="notesLoading"
        :error="notesError"
        :empty="!notesLoading && !notesError && notes.length === 0"
        variant="cards"
        :skeleton-count="3"
        :empty-title="emptyTitle"
        :empty-desc="emptyDesc"
        @retry="loadUserNotes(notePage)"
      >
        <template v-if="isSelf && (activeTab === 'published' || activeTab === 'drafts')" #action>
          <RouterLink to="/publish" class="cp-btn cp-btn--primary">去创作一篇笔记</RouterLink>
        </template>
      </PageState>

      <template v-else>
        <section class="editorial-grid" aria-label="成员笔记列表">
          <NoteCard
            v-for="note in notes"
            :key="note.id"
            :note="note"
            :show-status="isSelf && (activeTab === 'drafts' || activeTab === 'published')"
            @toggle-like="handleToggleLike"
          />
        </section>

        <div v-if="noteTotal > noteSize" class="pagination-wrap">
          <el-pagination
            v-model:current-page="notePage"
            :page-size="noteSize"
            :total="noteTotal"
            layout="prev, pager, next"
            background
            @current-change="loadUserNotes"
          />
        </div>
      </template>
    </template>

    <el-dialog
      v-model="followModal.open"
      :title="followModalTitle"
      width="440px"
    >
      <PageState
        v-if="followModal.loading || followModal.error || followModal.items.length === 0"
        :loading="followModal.loading"
        :error="followModal.error"
        :empty="!followModal.loading && !followModal.error && followModal.items.length === 0"
        :rows="4"
        empty-title="暂无相关成员"
        @retry="fetchFollowList"
      />
      <ul v-else class="follow-list">
        <li v-for="member in followModal.items" :key="member.id" class="follow-list__item">
          <RouterLink
            :to="`/users/${member.id}`"
            class="follow-list__user"
            @click="followModal.open = false"
          >
            <UserAvatar :src="member.avatarUrl" :name="member.nickname || member.username" :size="36" />
            <div class="follow-list__meta">
              <span class="follow-list__name">{{ member.nickname || member.username }}</span>
              <span class="follow-list__bio">{{ member.bio || `@${member.username}` }}</span>
            </div>
          </RouterLink>
          <button
            v-if="authStore.userId !== member.id"
            type="button"
            class="cp-btn"
            :class="member.followedByMe ? '' : 'cp-btn--soft'"
            @click="toggleModalMemberFollow(member)"
          >
            {{ member.followedByMe ? '已关注' : '关注' }}
          </button>
        </li>
      </ul>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { EditPen } from '@element-plus/icons-vue'
import { noteApi, userApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import UserAvatar from '@/components/UserAvatar.vue'
import NoteCard from '@/components/NoteCard.vue'
import PageState from '@/components/PageState.vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const profile = ref(null)
const profileLoading = ref(true)
const profileError = ref('')
const followPending = ref(false)

const activeTab = ref('published')
const notes = ref([])
const noteTotal = ref(0)
const notePage = ref(1)
const noteSize = 12
const notesLoading = ref(false)
const notesError = ref('')

const followModal = reactive({
  open: false,
  type: 'following',
  loading: false,
  error: '',
  items: [],
})

const targetUserId = computed(() => Number(route.params.id))
const isSelf = computed(() => authStore.isAuthenticated && authStore.userId === targetUserId.value)

const visibleTabs = computed(() => {
  const base = [{ key: 'published', label: '已发布作品' }]
  if (isSelf.value) {
    base.push({ key: 'drafts', label: '草稿箱' })
    base.push({ key: 'bookmarks', label: '我的收藏' })
  }
  base.push({ key: 'likes', label: isSelf.value ? '我赞过的' : '赞过的作品' })
  return base
})

const emptyTitle = computed(() => {
  const map = {
    published: '还没有已发布的探店笔记',
    drafts: '草稿箱还是空的',
    bookmarks: '还没有收藏任何笔记',
    likes: '还没有点赞过的笔记',
  }
  return map[activeTab.value] || '暂无内容'
})

const emptyDesc = computed(() => {
  if (activeTab.value === 'bookmarks') return '在浏览笔记时点击收藏，好去处会收纳在这里'
  if (activeTab.value === 'drafts') return '暂存的笔记草稿仅自己可见'
  return ''
})

const followModalTitle = computed(() => {
  if (followModal.type === 'following') return '关注列表'
  if (followModal.type === 'followers') return '粉丝列表'
  return '共同关注'
})

async function loadProfile() {
  profileLoading.value = true
  profileError.value = ''
  try {
    profile.value = await userApi.getProfile(targetUserId.value)
    if (!visibleTabs.value.some((t) => t.key === activeTab.value)) {
      activeTab.value = 'published'
    }
    await loadUserNotes(1)
  } catch (err) {
    profileError.value = err?.message || '无法加载成员主页'
  } finally {
    profileLoading.value = false
  }
}

async function loadUserNotes(page = 1) {
  notePage.value = page
  notesLoading.value = true
  notesError.value = ''
  try {
    const res = await userApi.getNotes(targetUserId.value, {
      tab: activeTab.value,
      page,
      size: noteSize,
    })
    notes.value = res?.items || []
    noteTotal.value = res?.total ?? notes.value.length
  } catch (err) {
    notesError.value = err?.message || '列表加载失败'
  } finally {
    notesLoading.value = false
  }
}

function switchTab(tabKey) {
  if (activeTab.value === tabKey) return
  activeTab.value = tabKey
  loadUserNotes(1)
}

async function handleToggleFollow() {
  if (!authStore.isAuthenticated) {
    ElMessage.info('登录后即可关注社区创作者')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  followPending.value = true
  const target = !profile.value.followedByMe
  try {
    const res = target
      ? await userApi.follow(targetUserId.value)
      : await userApi.unfollow(targetUserId.value)
    profile.value.followedByMe = res?.followed ?? target
    if (typeof res?.followerCount === 'number') {
      profile.value.followerCount = res.followerCount
    }
  } finally {
    followPending.value = false
  }
}

async function handleToggleLike(note) {
  if (!authStore.isAuthenticated) {
    ElMessage.info('登录后即可点赞')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const target = !note.liked
  const res = target ? await noteApi.like(note.id) : await noteApi.unlike(note.id)
  note.liked = res?.liked ?? target
  if (typeof res?.likeCount === 'number') {
    note.likeCount = res.likeCount
  }
}

function openFollowModal(type) {
  followModal.type = type
  followModal.open = true
  fetchFollowList()
}

async function fetchFollowList() {
  followModal.loading = true
  followModal.error = ''
  try {
    const fn =
      followModal.type === 'following'
        ? userApi.getFollowing
        : followModal.type === 'followers'
          ? userApi.getFollowers
          : userApi.getMutualFollowing
    const res = await fn(targetUserId.value, { page: 1, size: 50 })
    followModal.items = res?.items || []
  } catch (err) {
    followModal.error = err?.message || '名单加载失败'
  } finally {
    followModal.loading = false
  }
}

async function toggleModalMemberFollow(member) {
  if (!authStore.isAuthenticated) {
    ElMessage.info('请先登录')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const target = !member.followedByMe
  const res = target ? await userApi.follow(member.id) : await userApi.unfollow(member.id)
  member.followedByMe = res?.followed ?? target
}

watch(
  () => route.params.id,
  () => {
    if (route.name === 'UserProfile') {
      activeTab.value = 'published'
      loadProfile()
    }
  }
)

onMounted(loadProfile)
</script>

<style scoped>
.profile-page {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.profile-masthead {
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
  padding: 28px 30px;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}

.profile-masthead__main {
  display: flex;
  align-items: flex-start;
  gap: 22px;
  min-width: 0;
  flex: 1;
}

.profile-masthead__info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.profile-name-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.profile-name {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.role-badge {
  padding: 2px 8px;
  border: 1px solid var(--accent);
  color: var(--accent);
  font-size: 11.5px;
  font-weight: 600;
}

.profile-handle {
  font-family: var(--font-mono);
  font-size: 12.5px;
  color: var(--ink-3);
}

.profile-bio {
  font-size: 14px;
  color: var(--ink-2);
  max-width: 560px;
}

.profile-stats {
  display: flex;
  align-items: center;
  gap: 26px;
  flex-wrap: wrap;
  margin-top: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--border);
}

.profile-stat {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--ink-1);
}

.profile-stat--btn {
  cursor: pointer;
}

.profile-stat--btn:hover .profile-stat__label {
  color: var(--accent);
}

.profile-stat__num {
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 700;
}

.profile-stat__label {
  font-size: 12.5px;
  color: var(--ink-3);
}

.mutual-strip {
  margin-top: 6px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border: 1px solid var(--border-strong);
  background: var(--page);
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;
  width: fit-content;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.mutual-strip:hover {
  background: var(--panel-2);
  border-color: var(--ink-1);
}

.mutual-avatars {
  display: inline-flex;
  align-items: center;
}

.mutual-avatars > :deep(* + *) {
  margin-left: -6px;
}

.profile-masthead__actions {
  flex-shrink: 0;
}

.profile-tabs-bar {
  display: flex;
  align-items: center;
  gap: 26px;
  flex-wrap: wrap;
  border-bottom: 1px solid var(--border-strong);
}

.profile-tab {
  position: relative;
  border: none;
  background: transparent;
  padding: 10px 2px;
  font-size: 14px;
  font-weight: 500;
  color: var(--ink-3);
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.15s ease;
}

.profile-tab:hover {
  color: var(--ink-1);
}

.profile-tab.is-active {
  color: var(--accent);
  font-weight: 700;
}

.profile-tab.is-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  background: var(--accent);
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
  .profile-masthead {
    padding: 20px 18px;
  }
  .profile-masthead__main {
    flex-direction: column;
    gap: 14px;
  }
}

@media (max-width: 520px) {
  .editorial-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 22px;
  }
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

.follow-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-height: 400px;
  overflow-y: auto;
}

.follow-list__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.follow-list__item:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.follow-list__user {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.follow-list__meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.follow-list__name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-1);
}

.follow-list__bio {
  font-size: 12px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
