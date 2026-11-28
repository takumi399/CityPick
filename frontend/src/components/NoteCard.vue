<template>
  <article
    class="editorial-item"
    :class="[variant === 'lead' ? 'editorial-item--lead' : 'editorial-item--grid']"
    @click="goDetail"
  >
    <div class="editorial-item__media">
      <img
        v-if="coverSrc && !coverBroken"
        :src="coverSrc"
        :alt="note.title || '探店实景封面'"
        :loading="eager ? 'eager' : 'lazy'"
        @error="coverBroken = true"
      />
      <div v-else class="editorial-item__placeholder">
        <el-icon :size="28"><Picture /></el-icon>
      </div>
      <span
        v-if="showStatus && statusMeta"
        class="editorial-item__status"
        :class="`is-${note.status?.toLowerCase()}`"
      >
        {{ statusMeta.label }}
      </span>
    </div>

    <div class="editorial-item__body">
      <div class="editorial-item__kicker-line">
        <span v-if="channelLabel" class="editorial-item__channel">{{ channelLabel }}</span>
        <span v-if="channelLabel && note.spot" class="editorial-item__dot" aria-hidden="true">·</span>
        <span v-if="note.spot" class="editorial-item__spot">
          <el-icon :size="12"><Location /></el-icon>
          <span class="editorial-item__spot-text">{{ note.spot }}</span>
        </span>
      </div>

      <h3 class="editorial-item__title">{{ note.title }}</h3>

      <p v-if="variant === 'lead' && excerpt" class="editorial-item__excerpt">
        {{ excerpt }}
      </p>

      <div class="editorial-item__footer">
        <RouterLink
          v-if="authorId"
          :to="`/users/${authorId}`"
          class="editorial-item__author"
          @click.stop
        >
          <UserAvatar :src="authorAvatar" :name="authorName" :size="variant === 'lead' ? 28 : 22" />
          <span class="editorial-item__author-name">{{ authorName }}</span>
        </RouterLink>
        <div v-else class="editorial-item__author">
          <UserAvatar :src="authorAvatar" :name="authorName" :size="variant === 'lead' ? 28 : 22" />
          <span class="editorial-item__author-name">{{ authorName }}</span>
        </div>

        <div class="editorial-item__actions">
          <span v-if="variant === 'lead'" class="lead-read-cue">
            <span>阅读全文</span>
            <el-icon :size="13"><ArrowRight /></el-icon>
          </span>
          <button
            type="button"
            class="editorial-item__like"
            :class="{ 'is-liked': note.liked }"
            :aria-label="`点赞数 ${likeCount}`"
            @click.stop="handleLikeClick"
          >
            <HeartIcon :filled="Boolean(note.liked)" :size="14" />
            <span class="num-tabular">{{ formatCount(likeCount) }}</span>
          </button>
        </div>
      </div>
    </div>
  </article>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Location, Picture, ArrowRight } from '@element-plus/icons-vue'
import HeartIcon from '@/components/icons/HeartIcon.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { formatCount, NOTE_STATUS_META } from '@/utils/format'

const props = defineProps({
  note: {
    type: Object,
    required: true,
  },
  showStatus: {
    type: Boolean,
    default: false,
  },
  variant: {
    type: String,
    default: 'grid',
  },
  eager: {
    type: Boolean,
    default: false,
  },
})

const emit = defineEmits(['toggle-like'])
const router = useRouter()
const coverBroken = ref(false)

const coverSrc = computed(() => props.note.coverUrl || props.note.images?.[0] || '')
const authorId = computed(() => props.note.author?.id ?? props.note.authorId)
const authorName = computed(() => props.note.author?.nickname || props.note.authorNickname || '社区成员')
const authorAvatar = computed(() => props.note.author?.avatarUrl || props.note.authorAvatarUrl || '')
const channelLabel = computed(() => props.note.channel?.name || props.note.channelName || '')
const likeCount = computed(() => props.note.likeCount ?? 0)
const statusMeta = computed(() => (props.note.status ? NOTE_STATUS_META[props.note.status] : null))
const excerpt = computed(() => {
  const raw = (props.note.excerpt || props.note.contentSummary || props.note.content || '').trim()
  if (!raw) return ''
  return raw.length > 110 ? `${raw.slice(0, 110)}...` : raw
})

function goDetail() {
  router.push(`/notes/${props.note.id}`)
}

function handleLikeClick() {
  emit('toggle-like', props.note)
}
</script>

<style scoped>
.editorial-item {
  display: flex;
  flex-direction: column;
  cursor: pointer;
  border-bottom: 1px solid var(--border);
  padding-bottom: 16px;
  transition: border-color 0.2s ease;
}

.editorial-item:hover {
  border-bottom-color: var(--ink-1);
}

.editorial-item__media {
  position: relative;
  width: 100%;
  overflow: hidden;
  background: var(--panel-2);
  aspect-ratio: 4 / 5;
  border-radius: var(--r);
}

.editorial-item__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.55s cubic-bezier(0.16, 1, 0.3, 1);
}

.editorial-item:hover .editorial-item__media img {
  transform: scale(1.03);
}

.editorial-item__placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-3);
}

.editorial-item__status {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 3px 9px;
  border-radius: var(--r-sm);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.04em;
  background: rgba(16, 22, 20, 0.84);
  color: var(--on-accent);
}

.editorial-item__status.is-hidden {
  background: var(--accent-2);
}

.editorial-item__status.is-draft {
  background: rgba(54, 64, 60, 0.88);
}

.editorial-item__body {
  padding-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.editorial-item__kicker-line {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
  color: var(--ink-3);
}

.editorial-item__channel {
  color: var(--accent);
  font-weight: 600;
  letter-spacing: 0.02em;
  white-space: nowrap;
}

.editorial-item__dot {
  color: var(--border-strong);
}

.editorial-item__spot {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  min-width: 0;
}

.editorial-item__spot-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.editorial-item__title {
  font-family: var(--font-display);
  font-size: 17.5px;
  font-weight: 700;
  line-height: 1.4;
  letter-spacing: -0.015em;
  color: var(--ink-1);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.editorial-item:hover .editorial-item__title {
  color: var(--accent);
}

.editorial-item__excerpt {
  font-size: 14px;
  line-height: 1.75;
  color: var(--ink-2);
  margin-top: 4px;
}

.editorial-item__footer {
  margin-top: auto;
  padding-top: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.editorial-item__author {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  color: var(--ink-2);
  font-size: 12.5px;
}

.editorial-item__author:hover {
  color: var(--ink-1);
}

.editorial-item__author-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.editorial-item__actions {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.lead-read-cue {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--accent);
  letter-spacing: 0.03em;
}

.editorial-item__like {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  padding: 4px 6px;
  border-radius: var(--r-sm);
  color: var(--ink-3);
  font-size: 12.5px;
  cursor: pointer;
  flex-shrink: 0;
  transition: color 0.16s ease, background-color 0.16s ease;
}

.editorial-item__like:hover {
  background: var(--panel-2);
  color: var(--ink-1);
}

.editorial-item__like.is-liked {
  color: var(--accent-2);
}

/* 封面特辑（Lead Feature）跨栏版式 */
.editorial-item--lead {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 32px;
  align-items: stretch;
  padding: 0 0 28px;
  border-bottom: 1px solid var(--border-strong);
}

.editorial-item--lead .editorial-item__media {
  aspect-ratio: 16 / 10;
}

.editorial-item--lead .editorial-item__body {
  padding-top: 6px;
  padding-bottom: 4px;
  gap: 14px;
}

.editorial-item--lead .editorial-item__title {
  font-size: clamp(1.45rem, 2.3vw, 2rem);
  line-height: 1.28;
  letter-spacing: -0.02em;
  -webkit-line-clamp: 3;
}

.editorial-item--lead .editorial-item__footer {
  padding-top: 14px;
  border-top: 1px solid var(--border);
}

@media (max-width: 900px) {
  .editorial-item--lead {
    grid-template-columns: minmax(0, 1fr);
    gap: 16px;
    padding-bottom: 22px;
  }
  .editorial-item--lead .editorial-item__media {
    aspect-ratio: 4 / 3;
  }
}
</style>
