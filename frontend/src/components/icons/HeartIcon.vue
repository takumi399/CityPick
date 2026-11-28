<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    :fill="filled ? 'currentColor' : 'none'"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path
      d="M12 20.5c-.35 0-.7-.12-.98-.35C7.15 16.95 3.5 13.72 3.5 9.45 3.5 6.42 5.88 4 8.85 4c1.38 0 2.54.6 3.15 1.38C12.61 4.6 13.77 4 15.15 4 18.12 4 20.5 6.42 20.5 9.45c0 4.27-3.65 7.5-7.52 10.7-.28.23-.63.35-.98.35Z"
    />
  </svg>
</template>

<script setup>
defineProps({
  filled: {
    type: Boolean,
    default: false,
  },
  size: {
    type: [Number, String],
    default: 16,
  },
})
</script>
