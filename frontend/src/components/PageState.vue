<template>
  <div v-if="loading" class="cp-state-skeleton">
    <div v-if="variant === 'cards'" class="cp-skeleton-grid">
      <div v-for="n in skeletonCount" :key="n" class="cp-skeleton-card">
        <div class="cp-skeleton-thumb" :style="{ aspectRatio: '4/5' }"></div>
        <div class="cp-skeleton-body">
          <div class="cp-skeleton-line cp-skeleton-line--title"></div>
          <div class="cp-skeleton-line cp-skeleton-line--short"></div>
        </div>
      </div>
    </div>
    <el-skeleton v-else :rows="rows" animated />
  </div>

  <div v-else-if="error" class="cp-state-panel cp-state-panel--error" role="alert">
    <el-icon :size="26" class="cp-state-icon"><Warning /></el-icon>
    <h3 class="cp-state-title">{{ errorTitle }}</h3>
    <p class="cp-state-desc">{{ error }}</p>
    <button v-if="showRetry" type="button" class="cp-btn cp-btn--primary" @click="$emit('retry')">
      <el-icon><Refresh /></el-icon>
      <span>重新加载</span>
    </button>
  </div>

  <div v-else-if="empty" class="cp-state-panel">
    <el-icon :size="28" class="cp-state-icon"><Compass /></el-icon>
    <h3 class="cp-state-title">{{ emptyTitle }}</h3>
    <p v-if="emptyDesc" class="cp-state-desc">{{ emptyDesc }}</p>
    <div v-if="$slots.action" class="cp-state-action">
      <slot name="action" />
    </div>
  </div>
</template>

<script setup>
import { Warning, Refresh, Compass } from '@element-plus/icons-vue'

defineProps({
  loading: Boolean,
  error: {
    type: String,
    default: '',
  },
  empty: Boolean,
  variant: {
    type: String,
    default: 'list',
  },
  skeletonCount: {
    type: Number,
    default: 6,
  },
  rows: {
    type: Number,
    default: 5,
  },
  errorTitle: {
    type: String,
    default: '内容暂时无法加载',
  },
  emptyTitle: {
    type: String,
    default: '暂无相关内容',
  },
  emptyDesc: {
    type: String,
    default: '',
  },
  showRetry: {
    type: Boolean,
    default: true,
  },
})

defineEmits(['retry'])
</script>

<style scoped>
.cp-state-skeleton {
  width: 100%;
}

.cp-skeleton-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 28px;
}

@media (max-width: 960px) {
  .cp-skeleton-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 18px;
  }
}

@media (max-width: 520px) {
  .cp-skeleton-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 18px;
  }
}

.cp-skeleton-card {
  border-bottom: 1px solid var(--border);
  padding-bottom: 14px;
}

.cp-skeleton-thumb {
  width: 100%;
  background: linear-gradient(90deg, var(--panel-2) 25%, var(--panel-hover) 50%, var(--panel-2) 75%);
  background-size: 200% 100%;
  animation: cp-shimmer 1.4s infinite linear;
}

.cp-skeleton-body {
  padding-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.cp-skeleton-line {
  height: 13px;
  background: var(--panel-2);
}

.cp-skeleton-line--title {
  width: 82%;
}

.cp-skeleton-line--short {
  width: 48%;
}

@keyframes cp-shimmer {
  0% {
    background-position: 200% 0;
  }
  100% {
    background-position: -200% 0;
  }
}

.cp-state-panel {
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
  padding: 48px 24px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.cp-state-icon {
  color: var(--ink-3);
}

.cp-state-panel--error .cp-state-icon {
  color: var(--danger);
}

.cp-state-title {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  color: var(--ink-1);
}

.cp-state-desc {
  font-size: 13.5px;
  color: var(--ink-3);
  max-width: 420px;
}

.cp-state-action {
  margin-top: 8px;
}
</style>
