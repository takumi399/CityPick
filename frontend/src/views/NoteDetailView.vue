<template>
  <div class="cp-container detail-page">
    <div class="detail-breadcrumb">
      <button type="button" class="cp-btn cp-btn--ghost back-btn" @click="goBack">
        <el-icon :size="14"><ArrowLeft /></el-icon>
        <span>返回刊载列表</span>
      </button>
    </div>

    <PageState
      v-if="loading || errorMessage || !note"
      :loading="loading"
      :error="errorMessage"
      :empty="!loading && !errorMessage && !note"
      :rows="10"
      empty-title="未找到该探店笔记"
      empty-desc="该笔记可能已被作者删除或暂不可见"
      @retry="loadNote"
    >
      <template #action>
        <RouterLink to="/" class="cp-btn cp-btn--primary">返回发现志</RouterLink>
      </template>
    </PageState>

    <template v-else>
      <div
        v-if="note.status === 'HIDDEN'"
        class="status-banner status-banner--danger"
        role="status"
      >
        <el-icon :size="18"><Warning /></el-icon>
        <div class="status-banner__text">
          <strong>该笔记当前处于已下架状态，普通成员无法在社区查看。</strong>
          <span>下架原因：{{ note.takedownReason || '内容不符合社区规范' }}</span>
        </div>
      </div>

      <div
        v-else-if="note.status === 'DRAFT'"
        class="status-banner status-banner--warn"
        role="status"
      >
        <el-icon :size="18"><EditPen /></el-icon>
        <div class="status-banner__text">
          <strong>当前为草稿预览，仅你本人可见。</strong>
          <span>你可以在编辑页完善图文后正式发布。</span>
        </div>
      </div>

      <article class="spread-layout">
        <section class="gallery-pane" aria-label="笔记实景图集">
          <div class="gallery-stage">
            <img
              v-if="images.length"
              :src="images[currentImageIndex]"
              :alt="`${note.title} 配图 ${currentImageIndex + 1}`"
              class="gallery-stage__img"
            />
            <div v-else class="gallery-stage__empty">
              <el-icon :size="36"><Picture /></el-icon>
            </div>

            <button
              v-if="images.length > 1"
              type="button"
              class="gallery-arrow gallery-arrow--prev"
              aria-label="上一张图片"
              @click="prevImage"
            >
              <el-icon :size="17"><ArrowLeft /></el-icon>
            </button>
            <button
              v-if="images.length > 1"
              type="button"
              class="gallery-arrow gallery-arrow--next"
              aria-label="下一张图片"
              @click="nextImage"
            >
              <el-icon :size="17"><ArrowRight /></el-icon>
            </button>

            <span v-if="images.length > 1" class="gallery-counter num-tabular">
              {{ String(currentImageIndex + 1).padStart(2, '0') }} / {{ String(images.length).padStart(2, '0') }}
            </span>
          </div>

          <div v-if="images.length > 1" class="gallery-thumbs">
            <button
              v-for="(imgUrl, idx) in images"
              :key="`${imgUrl}-${idx}`"
              type="button"
              class="gallery-thumb"
              :class="{ 'is-active': idx === currentImageIndex }"
              :aria-label="`切换到第 ${idx + 1} 张图片`"
              @click="currentImageIndex = idx"
            >
              <img :src="imgUrl" :alt="`缩略图 ${idx + 1}`" />
            </button>
          </div>
        </section>

        <section class="column-pane">
          <div class="author-bar">
            <RouterLink
              v-if="note.author?.id"
              :to="`/users/${note.author.id}`"
              class="author-bar__info"
            >
              <UserAvatar
                :src="note.author?.avatarUrl"
                :name="note.author?.nickname || note.author?.username"
                :size="40"
              />
              <div class="author-bar__text">
                <span class="author-bar__name">{{ note.author?.nickname || note.author?.username }}</span>
                <span v-if="note.author?.bio" class="author-bar__bio">{{ note.author.bio }}</span>
              </div>
            </RouterLink>

            <div class="author-bar__actions">
              <template v-if="isAuthor">
                <RouterLink :to="`/notes/${note.id}/edit`" class="cp-btn">
                  <el-icon :size="14"><Edit /></el-icon>
                  <span>编辑</span>
                </RouterLink>
                <button type="button" class="cp-btn cp-btn--danger-outline" @click="handleDeleteNote">
                  <el-icon :size="14"><Delete /></el-icon>
                  <span>删除</span>
                </button>
              </template>
              <button
                v-else-if="note.author?.id"
                type="button"
                class="cp-btn"
                :class="note.authorFollowed ? '' : 'cp-btn--primary'"
                :disabled="followPending"
                @click="handleToggleFollow"
              >
                <span>{{ note.authorFollowed ? '已关注' : '关注作者' }}</span>
              </button>
            </div>
          </div>

          <div class="detail-meta">
            <span v-if="note.channel?.name" class="detail-channel">{{ note.channel.name }}</span>
            <span v-if="note.spot" class="detail-spot">
              <el-icon :size="13"><Location /></el-icon>
              <span>{{ note.spot }}</span>
            </span>
            <span class="detail-time num-tabular">{{ formatDateTime(note.publishedAt || note.createdAt) }}</span>
          </div>

          <h1 class="detail-title">{{ note.title }}</h1>

          <div class="detail-content">{{ note.content }}</div>

          <div v-if="note.tags?.length" class="detail-tags">
            <RouterLink
              v-for="tag in note.tags"
              :key="tag"
              :to="{ path: '/', query: { tag } }"
              class="detail-tag"
            >
              #{{ tag }}
            </RouterLink>
          </div>

          <div class="engagement-bar">
            <div class="engagement-actions">
              <button
                type="button"
                class="engage-btn"
                :class="{ 'is-active': note.liked }"
                :disabled="likePending || note.status !== 'PUBLISHED'"
                @click="handleToggleLike"
              >
                <HeartIcon :filled="Boolean(note.liked)" :size="16" />
                <span>点赞</span>
                <span class="num-tabular">{{ formatCount(note.likeCount) }}</span>
              </button>

              <button
                type="button"
                class="engage-btn"
                :class="{ 'is-bookmarked': note.bookmarked }"
                :disabled="bookmarkPending || note.status !== 'PUBLISHED'"
                @click="handleToggleBookmark"
              >
                <el-icon :size="16"><StarFilled v-if="note.bookmarked" /><Star v-else /></el-icon>
                <span>收藏</span>
                <span class="num-tabular">{{ formatCount(note.bookmarkCount) }}</span>
              </button>
            </div>

            <div class="engagement-stats">
              <span class="stat-item num-tabular">
                <el-icon :size="14"><ChatDotRound /></el-icon>
                <span>{{ formatCount(note.commentCount) }} 评论</span>
              </span>
              <span class="stat-item num-tabular">
                <el-icon :size="14"><View /></el-icon>
                <span>{{ formatCount(note.viewCount) }} 浏览</span>
              </span>
              <span v-if="note.hotScore !== undefined && note.hotScore !== null" class="stat-item stat-item--score num-tabular">
                热度 {{ formatScore(note.hotScore) }}
              </span>
            </div>
          </div>

          <section class="comments-section" aria-label="评论区">
            <div class="comments-head">
              <h2 class="comments-title">
                读者回响 <span class="comments-count num-tabular">({{ commentTotal }})</span>
              </h2>
            </div>

            <div v-if="authStore.isAuthenticated && note.status === 'PUBLISHED'" class="comment-composer">
              <el-input
                v-model="newCommentText"
                type="textarea"
                :rows="3"
                maxlength="500"
                show-word-limit
                placeholder="分享你的真实探店感受或补充细节..."
              />
              <div class="comment-composer__foot">
                <button
                  type="button"
                  class="cp-btn cp-btn--primary"
                  :disabled="commentSubmitting || !newCommentText.trim()"
                  @click="submitRootComment"
                >
                  {{ commentSubmitting ? '发送中...' : '发表评论' }}
                </button>
              </div>
            </div>

            <div v-else-if="!authStore.isAuthenticated && note.status === 'PUBLISHED'" class="comment-login-hint">
              <span>登录后可点赞、收藏并参与两级评论互动</span>
              <RouterLink
                :to="{ path: '/login', query: { redirect: route.fullPath } }"
                class="cp-btn cp-btn--soft"
              >
                去登录
              </RouterLink>
            </div>

            <PageState
              v-if="commentsLoading || commentsError || comments.length === 0"
              :loading="commentsLoading"
              :error="commentsError"
              :empty="!commentsLoading && !commentsError && comments.length === 0"
              :rows="4"
              empty-title="还没有人评论"
              empty-desc="来写下第一条实地探店反馈吧"
              @retry="loadComments(commentPage)"
            />

            <div v-else class="comment-list">
              <div v-for="comment in comments" :key="comment.id" class="comment-item">
                <div class="comment-row">
                  <RouterLink v-if="comment.user?.id" :to="`/users/${comment.user.id}`">
                    <UserAvatar
                      :src="comment.user?.avatarUrl"
                      :name="comment.user?.nickname || comment.user?.username"
                      :size="30"
                    />
                  </RouterLink>
                  <div class="comment-body">
                    <div class="comment-meta">
                      <RouterLink
                        v-if="comment.user?.id"
                        :to="`/users/${comment.user.id}`"
                        class="comment-author"
                      >
                        {{ comment.user?.nickname || comment.user?.username }}
                      </RouterLink>
                      <span v-if="comment.user?.id === note.author?.id" class="author-badge">作者</span>
                      <span class="comment-time">{{ formatRelativeTime(comment.createdAt) }}</span>
                    </div>
                    <p class="comment-text">{{ comment.content }}</p>
                    <div class="comment-ops">
                      <button
                        v-if="note.status === 'PUBLISHED'"
                        type="button"
                        class="comment-op-btn"
                        @click="openReplyBox(comment.id, comment.user)"
                      >
                        回复
                      </button>
                      <button
                        v-if="canDeleteComment(comment)"
                        type="button"
                        class="comment-op-btn comment-op-btn--danger"
                        @click="handleDeleteComment(comment.id)"
                      >
                        删除
                      </button>
                    </div>

                    <div v-if="comment.replies?.length" class="reply-list">
                      <div v-for="reply in comment.replies" :key="reply.id" class="reply-item">
                        <RouterLink v-if="reply.user?.id" :to="`/users/${reply.user.id}`">
                          <UserAvatar
                            :src="reply.user?.avatarUrl"
                            :name="reply.user?.nickname || reply.user?.username"
                            :size="24"
                          />
                        </RouterLink>
                        <div class="comment-body">
                          <div class="comment-meta">
                            <RouterLink
                              v-if="reply.user?.id"
                              :to="`/users/${reply.user.id}`"
                              class="comment-author"
                            >
                              {{ reply.user?.nickname || reply.user?.username }}
                            </RouterLink>
                            <span v-if="reply.user?.id === note.author?.id" class="author-badge">作者</span>
                            <span v-if="reply.replyToUser" class="reply-target">
                              回复 @{{ reply.replyToUser.nickname || reply.replyToUser.username }}
                            </span>
                            <span class="comment-time">{{ formatRelativeTime(reply.createdAt) }}</span>
                          </div>
                          <p class="comment-text">{{ reply.content }}</p>
                          <div class="comment-ops">
                            <button
                              v-if="note.status === 'PUBLISHED'"
                              type="button"
                              class="comment-op-btn"
                              @click="openReplyBox(comment.id, reply.user)"
                            >
                              回复
                            </button>
                            <button
                              v-if="canDeleteComment(reply)"
                              type="button"
                              class="comment-op-btn comment-op-btn--danger"
                              @click="handleDeleteComment(reply.id)"
                            >
                              删除
                            </button>
                          </div>
                        </div>
                      </div>
                    </div>

                    <div v-if="replyTarget.rootId === comment.id" class="reply-composer">
                      <el-input
                        v-model="replyTarget.content"
                        type="textarea"
                        :rows="2"
                        maxlength="500"
                        :placeholder="`回复 @${replyTarget.replyToNickname}...`"
                      />
                      <div class="reply-composer__actions">
                        <button type="button" class="cp-btn cp-btn--ghost" @click="cancelReply">取消</button>
                        <button
                          type="button"
                          class="cp-btn cp-btn--primary"
                          :disabled="replySubmitting || !replyTarget.content.trim()"
                          @click="submitReply"
                        >
                          {{ replySubmitting ? '发送中...' : '发送回复' }}
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <div v-if="commentTotal > commentSize" class="comments-pagination">
              <el-pagination
                v-model:current-page="commentPage"
                :page-size="commentSize"
                :total="commentTotal"
                layout="prev, pager, next"
                background
                @current-change="loadComments"
              />
            </div>
          </section>
        </section>
      </article>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowLeft,
  ArrowRight,
  Warning,
  EditPen,
  Picture,
  Edit,
  Delete,
  Location,
  Star,
  StarFilled,
  ChatDotRound,
  View,
} from '@element-plus/icons-vue'
import { noteApi, userApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { formatCount, formatDateTime, formatRelativeTime, formatScore } from '@/utils/format'
import HeartIcon from '@/components/icons/HeartIcon.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import PageState from '@/components/PageState.vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const note = ref(null)
const loading = ref(true)
const errorMessage = ref('')
const currentImageIndex = ref(0)

const likePending = ref(false)
const bookmarkPending = ref(false)
const followPending = ref(false)

const comments = ref([])
const commentTotal = ref(0)
const commentPage = ref(1)
const commentSize = 20
const commentsLoading = ref(false)
const commentsError = ref('')

const newCommentText = ref('')
const commentSubmitting = ref(false)
const replySubmitting = ref(false)

const replyTarget = reactive({
  rootId: null,
  replyToUserId: null,
  replyToNickname: '',
  content: '',
})

const noteId = computed(() => Number(route.params.id))

const images = computed(() => {
  if (!note.value) return []
  if (Array.isArray(note.value.images) && note.value.images.length) {
    return note.value.images
  }
  return note.value.coverUrl ? [note.value.coverUrl] : []
})

const isAuthor = computed(() => {
  if (!authStore.isAuthenticated || !note.value?.author?.id) return false
  return authStore.userId === note.value.author.id
})

function goBack() {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.push('/')
  }
}

function prevImage() {
  if (!images.value.length) return
  currentImageIndex.value = (currentImageIndex.value - 1 + images.value.length) % images.value.length
}

function nextImage() {
  if (!images.value.length) return
  currentImageIndex.value = (currentImageIndex.value + 1) % images.value.length
}

function canDeleteComment(item) {
  if (!authStore.isAuthenticated) return false
  if (authStore.isAdmin) return true
  if (isAuthor.value) return true
  return item.user?.id === authStore.userId
}

async function loadNote() {
  loading.value = true
  errorMessage.value = ''
  currentImageIndex.value = 0
  try {
    note.value = await noteApi.getDetail(noteId.value)
    await loadComments(1)
  } catch (err) {
    errorMessage.value = err?.message || '无法读取该笔记详情'
  } finally {
    loading.value = false
  }
}

async function loadComments(page = 1) {
  commentPage.value = page
  commentsLoading.value = true
  commentsError.value = ''
  try {
    const res = await noteApi.getComments(noteId.value, { page, size: commentSize })
    comments.value = res?.items || []
    commentTotal.value = res?.total ?? comments.value.length
  } catch (err) {
    commentsError.value = err?.message || '评论加载失败'
  } finally {
    commentsLoading.value = false
  }
}

function ensureLogin() {
  if (authStore.isAuthenticated) return true
  ElMessage.info('请先登录后再操作')
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function handleToggleLike() {
  if (!ensureLogin() || !note.value) return
  likePending.value = true
  const target = !note.value.liked
  try {
    const res = target ? await noteApi.like(note.value.id) : await noteApi.unlike(note.value.id)
    note.value.liked = res?.liked ?? target
    if (typeof res?.likeCount === 'number') note.value.likeCount = res.likeCount
    if (typeof res?.hotScore === 'number') note.value.hotScore = res.hotScore
  } finally {
    likePending.value = false
  }
}

async function handleToggleBookmark() {
  if (!ensureLogin() || !note.value) return
  bookmarkPending.value = true
  const target = !note.value.bookmarked
  try {
    const res = target
      ? await noteApi.bookmark(note.value.id)
      : await noteApi.unbookmark(note.value.id)
    note.value.bookmarked = res?.bookmarked ?? target
    if (typeof res?.bookmarkCount === 'number') note.value.bookmarkCount = res.bookmarkCount
    if (typeof res?.hotScore === 'number') note.value.hotScore = res.hotScore
  } finally {
    bookmarkPending.value = false
  }
}

async function handleToggleFollow() {
  if (!ensureLogin() || !note.value?.author?.id) return
  followPending.value = true
  const target = !note.value.authorFollowed
  try {
    const res = target
      ? await userApi.follow(note.value.author.id)
      : await userApi.unfollow(note.value.author.id)
    note.value.authorFollowed = res?.followed ?? target
    ElMessage.success(note.value.authorFollowed ? '已关注作者' : '已取消关注')
  } finally {
    followPending.value = false
  }
}

async function handleDeleteNote() {
  try {
    await ElMessageBox.confirm('确定要删除这篇探店笔记吗？删除后将无法恢复。', '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
    await noteApi.remove(note.value.id)
    ElMessage.success('笔记已删除')
    router.push(`/users/${authStore.userId}`)
  } catch {
    // cancelled or error handled
  }
}

async function submitRootComment() {
  if (!ensureLogin() || !newCommentText.value.trim()) return
  commentSubmitting.value = true
  try {
    await noteApi.createComment(note.value.id, {
      content: newCommentText.value.trim(),
      rootId: null,
      replyToUserId: null,
    })
    newCommentText.value = ''
    note.value.commentCount = (note.value.commentCount || 0) + 1
    ElMessage.success('评论已发布')
    await loadComments(1)
  } finally {
    commentSubmitting.value = false
  }
}

function openReplyBox(rootId, targetUser) {
  if (!ensureLogin()) return
  replyTarget.rootId = rootId
  replyTarget.replyToUserId = targetUser?.id ?? null
  replyTarget.replyToNickname = targetUser?.nickname || targetUser?.username || '成员'
  replyTarget.content = ''
}

function cancelReply() {
  replyTarget.rootId = null
  replyTarget.replyToUserId = null
  replyTarget.replyToNickname = ''
  replyTarget.content = ''
}

async function submitReply() {
  if (!ensureLogin() || !replyTarget.rootId || !replyTarget.content.trim()) return
  replySubmitting.value = true
  try {
    await noteApi.createComment(note.value.id, {
      content: replyTarget.content.trim(),
      rootId: replyTarget.rootId,
      replyToUserId: replyTarget.replyToUserId,
    })
    cancelReply()
    note.value.commentCount = (note.value.commentCount || 0) + 1
    ElMessage.success('回复已发送')
    await loadComments(commentPage.value)
  } finally {
    replySubmitting.value = false
  }
}

async function handleDeleteComment(commentId) {
  try {
    await ElMessageBox.confirm('确定删除这条评论吗？一级评论下的全部回复也会一并移除。', '删除评论', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    })
    await noteApi.deleteComment(commentId)
    ElMessage.success('已删除评论')
    const refreshed = await noteApi.getDetail(noteId.value)
    note.value.commentCount = refreshed.commentCount
    await loadComments(commentPage.value)
  } catch {
    // cancelled
  }
}

watch(
  () => route.params.id,
  () => {
    if (route.name === 'NoteDetail') {
      loadNote()
    }
  }
)

onMounted(loadNote)
</script>

<style scoped>
.detail-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.detail-breadcrumb {
  display: flex;
  align-items: center;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
}

.back-btn {
  padding-left: 4px;
  padding-right: 10px;
}

.status-banner {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 18px;
  border-radius: var(--r);
  border: 1px solid var(--border-strong);
}

.status-banner--danger {
  background: var(--danger-soft);
  border-color: rgba(155, 44, 36, 0.35);
  color: var(--danger);
}

.status-banner--warn {
  background: var(--warning-soft);
  border-color: rgba(142, 91, 22, 0.35);
  color: var(--warning);
}

.status-banner__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13.5px;
}

.spread-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 40px;
  align-items: start;
}

.gallery-pane {
  position: sticky;
  top: calc(var(--nav-h) + 22px);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.gallery-stage {
  position: relative;
  width: 100%;
  aspect-ratio: 4 / 5;
  max-height: 76vh;
  background: var(--panel-2);
  border-radius: var(--r);
  overflow: hidden;
  border: 1px solid var(--border);
}

.gallery-stage__img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.gallery-stage__empty {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-3);
}

.gallery-arrow {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  width: 36px;
  height: 36px;
  border-radius: var(--r-sm);
  border: 1px solid rgba(244, 246, 243, 0.38);
  background: rgba(16, 22, 20, 0.68);
  color: var(--on-accent);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background-color 0.16s ease;
}

.gallery-arrow:hover {
  background: rgba(16, 22, 20, 0.88);
}

.gallery-arrow--prev {
  left: 12px;
}

.gallery-arrow--next {
  right: 12px;
}

.gallery-counter {
  position: absolute;
  right: 12px;
  bottom: 12px;
  padding: 4px 10px;
  border-radius: var(--r-sm);
  background: rgba(16, 22, 20, 0.78);
  color: var(--on-accent);
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
}

.gallery-thumbs {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding-bottom: 2px;
}

.gallery-thumb {
  width: 64px;
  height: 64px;
  padding: 0;
  border-radius: var(--r-sm);
  overflow: hidden;
  border: 2px solid transparent;
  background: var(--panel-2);
  cursor: pointer;
  flex-shrink: 0;
  opacity: 0.65;
  transition: opacity 0.16s ease, border-color 0.16s ease;
}

.gallery-thumb.is-active,
.gallery-thumb:hover {
  opacity: 1;
}

.gallery-thumb.is-active {
  border-color: var(--accent);
}

.gallery-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.column-pane {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
  padding-top: 2px;
}

.author-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--border-strong);
  flex-wrap: wrap;
}

.author-bar__info {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.author-bar__text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.author-bar__name {
  font-family: var(--font-display);
  font-size: 15.5px;
  font-weight: 700;
  color: var(--ink-1);
}

.author-bar__bio {
  font-size: 12.5px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 240px;
}

.author-bar__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.cp-btn--danger-outline {
  color: var(--danger);
  border-color: rgba(155, 44, 36, 0.30);
}

.cp-btn--danger-outline:hover {
  background: var(--danger-soft);
  border-color: var(--danger);
}

.detail-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  font-size: 12.5px;
  color: var(--ink-3);
}

.detail-channel {
  color: var(--accent);
  font-weight: 700;
  letter-spacing: 0.04em;
}

.detail-spot {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: var(--ink-2);
}

.detail-title {
  font-family: var(--font-display);
  font-size: clamp(1.55rem, 2.4vw, 2.05rem);
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.02em;
  color: var(--ink-1);
}

.detail-content {
  font-size: 15.5px;
  line-height: 1.88;
  color: var(--ink-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.detail-tag {
  font-size: 12.5px;
  color: var(--ink-3);
  transition: color 0.15s ease;
}

.detail-tag:hover {
  color: var(--accent);
  text-decoration: underline;
  text-underline-offset: 4px;
}

.engagement-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 16px 0;
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
}

.engagement-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.engage-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 16px;
  border-radius: var(--r-sm);
  border: 1px solid var(--border-strong);
  background: var(--bg);
  color: var(--ink-1);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.16s ease, border-color 0.16s ease, color 0.16s ease;
}

.engage-btn:hover:not(:disabled) {
  background: var(--panel-2);
  border-color: var(--ink-1);
}

.engage-btn.is-active {
  background: var(--accent-2-soft);
  border-color: var(--accent-2);
  color: var(--accent-2);
}

.engage-btn.is-bookmarked {
  background: var(--accent-soft);
  border-color: var(--accent);
  color: var(--accent);
}

.engagement-stats {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  font-size: 12.5px;
  color: var(--ink-3);
}

.stat-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.stat-item--score {
  color: var(--accent);
  font-weight: 700;
}

.comments-section {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-top: 4px;
}

.comments-title {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
}

.comments-count {
  color: var(--ink-3);
  font-weight: 500;
}

.comment-composer {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.comment-composer__foot {
  display: flex;
  justify-content: flex-end;
}

.comment-login-hint {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid var(--border-strong);
  background: var(--bg);
  font-size: 13.5px;
  color: var(--ink-2);
}

.comment-list {
  display: flex;
  flex-direction: column;
}

.comment-item {
  padding: 16px 0;
  border-bottom: 1px solid var(--border);
}

.comment-item:last-child {
  border-bottom: none;
}

.comment-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.comment-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.comment-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 12.5px;
}

.comment-author {
  font-weight: 600;
  color: var(--ink-1);
}

.author-badge {
  padding: 1px 6px;
  border: 1px solid var(--accent);
  color: var(--accent);
  font-size: 10.5px;
  font-weight: 600;
}

.reply-target {
  color: var(--ink-3);
}

.comment-time {
  color: var(--ink-3);
}

.comment-text {
  font-size: 14px;
  line-height: 1.65;
  color: var(--ink-1);
  word-break: break-word;
}

.comment-ops {
  display: flex;
  align-items: center;
  gap: 14px;
}

.comment-op-btn {
  border: none;
  background: transparent;
  padding: 0;
  font-size: 12.5px;
  color: var(--ink-3);
  cursor: pointer;
}

.comment-op-btn:hover {
  color: var(--ink-1);
}

.comment-op-btn--danger:hover {
  color: var(--danger);
}

.reply-list {
  margin-top: 10px;
  padding-left: 14px;
  border-left: 1.5px solid var(--border-strong);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.reply-item {
  display: flex;
  align-items: flex-start;
  gap: 9px;
}

.reply-composer {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.reply-composer__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.comments-pagination {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}

@media (max-width: 960px) {
  .spread-layout {
    grid-template-columns: minmax(0, 1fr);
    gap: 24px;
  }
  .gallery-pane {
    position: static;
  }
  .gallery-stage {
    max-height: 64vh;
  }
}
</style>
