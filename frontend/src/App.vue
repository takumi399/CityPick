<template>
  <RouterView />
</template>

<script setup>
import { onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()
const router = useRouter()
const route = useRoute()

function onUnauthorized() {
  authStore.clearSession()
  if (route.meta?.requiresAuth) {
    router.push({
      path: '/login',
      query: { redirect: route.fullPath },
    })
  }
}

onMounted(() => {
  window.addEventListener('citypick:unauthorized', onUnauthorized)
})

onUnmounted(() => {
  window.removeEventListener('citypick:unauthorized', onUnauthorized)
})
</script>
