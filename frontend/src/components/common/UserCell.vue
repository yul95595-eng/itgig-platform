<script setup lang="ts">
import { useRouter } from 'vue-router'
import { avatarText } from '@/utils/format'
import LevelBadge from './LevelBadge.vue'

interface MiniUser {
  id: number
  nickname: string
  avatarUrl: string | null
  level?: number
  levelName?: string
}

const props = withDefaults(defineProps<{
  user: MiniUser | null | undefined
  link?: boolean
  size?: 'small' | 'default' | 'large'
  showLevel?: boolean
}>(), {
  link: true,
  size: 'default',
  showLevel: true,
})

const router = useRouter()

function go() {
  if (props.link && props.user) router.push(`/developers/${props.user.id}`)
}
</script>

<template>
  <div v-if="user" class="ig-ucell" :class="[`is-${size}`, { 'is-link': link }]" @click="go">
    <span class="ig-avatar" :class="size === 'small' ? 'is-sm' : size === 'large' ? 'is-lg' : ''">
      <img v-if="user.avatarUrl" :src="user.avatarUrl" :alt="user.nickname" />
      <template v-else>{{ avatarText(user.nickname) }}</template>
    </span>
    <span class="ig-ucell__body">
      <span class="ig-ucell__name">{{ user.nickname }}</span>
      <LevelBadge v-if="showLevel && user.level" :level="user.level" :name="user.levelName" size="small" />
    </span>
  </div>
  <span v-else class="ig-ucell__empty">-</span>
</template>

<style scoped>
.ig-ucell {
  display: inline-flex;
  align-items: center;
  gap: var(--ig-sp-2);
  min-width: 0;
}
.ig-ucell.is-link {
  cursor: pointer;
}
.ig-ucell.is-link:hover .ig-ucell__name {
  color: var(--ig-jade-600);
}
.ig-ucell__body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  align-items: flex-start;
}
.ig-ucell__name {
  font-weight: 600;
  color: var(--ig-ink-700);
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--ig-fs-sm);
}
.is-large .ig-ucell__name {
  font-size: var(--ig-fs-md);
}
.ig-ucell__empty {
  color: var(--ig-ink-300);
}
</style>
