<script setup lang="ts">
import { watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'

/**
 * SSE 生命周期：登录即订阅，登出即断开。
 * token 变化（换号登录）先 stop 再 start。
 */
const auth = useAuthStore()
const notif = useNotificationStore()

watch(
  () => auth.token,
  (token) => {
    if (token) {
      void notif.start(token)
    } else {
      notif.stop()
    }
  },
  { immediate: true },
)
</script>

<template>
  <router-view v-slot="{ Component }">
    <transition name="ig-fade" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>
