<template>
  <span
    class="cp-avatar"
    :style="{ width: `${size}px`, height: `${size}px`, fontSize: `${Math.max(11, Math.round(size * 0.42))}px` }"
  >
    <img
      v-if="src && !imgFailed"
      :src="src"
      :alt="name || '成员头像'"
      loading="lazy"
      @error="imgFailed = true"
    />
    <span v-else class="cp-avatar__fallback">{{ initial }}</span>
  </span>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { getInitials } from '@/utils/format'

const props = defineProps({
  src: {
    type: String,
    default: '',
  },
  name: {
    type: String,
    default: '',
  },
  size: {
    type: Number,
    default: 28,
  },
})

const imgFailed = ref(false)
watch(
  () => props.src,
  () => {
    imgFailed.value = false
  }
)

const initial = computed(() => getInitials(props.name))
</script>

<style scoped>
.cp-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  background: var(--panel-2);
  border: 1px solid var(--border-strong);
  color: var(--ink-1);
  font-family: var(--font-display);
  font-weight: 700;
}

.cp-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cp-avatar__fallback {
  line-height: 1;
  user-select: none;
}
</style>
