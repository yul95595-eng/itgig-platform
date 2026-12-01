<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'

interface NavItem {
  path: string
  label: string
  icon: string
  /** 命中这些路由名时高亮 */
  names: string[]
  badge?: () => number
}
interface NavGroup {
  title: string
  items: NavItem[]
}

const props = withDefaults(defineProps<{
  collapsed?: boolean
}>(), {
  collapsed: false,
})

const emit = defineEmits<{ (e: 'navigate'): void }>()

const route = useRoute()
const auth = useAuthStore()
const notif = useNotificationStore()

const groups = computed<NavGroup[]>(() => {
  const dev = auth.effectiveIdentity === 'DEVELOPER'
  const workItems: NavItem[] = dev
    ? [
        { path: '/requirements', label: '我要接单', icon: 'Search', names: ['requirement-hall', 'requirement-detail'] },
        { path: '/proposals', label: '我的投标', icon: 'Tickets', names: ['my-proposals'] },
        { path: '/projects', label: '我的项目', icon: 'Briefcase', names: ['my-projects', 'project-workbench', 'project-review'] },
      ]
    : [
        { path: '/requirements/new', label: '发布需求', icon: 'EditPen', names: ['requirement-publish', 'requirement-edit'] },
        { path: '/me/requirements', label: '我的需求', icon: 'Postcard', names: ['my-requirements'] },
        { path: '/projects', label: '我的项目', icon: 'Briefcase', names: ['my-projects', 'project-workbench', 'project-review'] },
      ]

  const result: NavGroup[] = [
    {
      title: '发现',
      items: [
        { path: '/', label: '首页', icon: 'HomeFilled', names: ['home'] },
        ...(dev
          ? [{ path: '/developers', label: '开发者市场', icon: 'Avatar', names: ['developer-market', 'developer-profile'] }]
          : [
              { path: '/requirements', label: '需求大厅', icon: 'Grid', names: ['requirement-hall', 'requirement-detail'] },
              { path: '/developers', label: '开发者市场', icon: 'Avatar', names: ['developer-market', 'developer-profile'] },
            ]),
      ],
    },
    {
      title: dev ? '接单工作台' : '发包工作台',
      items: workItems,
    },
    {
      title: '我的账户',
      items: [
        { path: '/wallet', label: '我的钱包', icon: 'Wallet', names: ['wallet'] },
        { path: '/growth', label: '我的等级', icon: 'Medal', names: ['growth'] },
        { path: '/messages', label: '消息中心', icon: 'ChatDotRound', names: ['messages', 'chat-conversation'], badge: () => notif.unreadMessages },
        { path: '/notifications', label: '通知中心', icon: 'Bell', names: ['notifications'], badge: () => notif.unreadNotifications },
        { path: '/profile', label: '个人中心', icon: 'User', names: ['profile'] },
        { path: '/settings', label: '账号设置', icon: 'Setting', names: ['settings'] },
      ],
    },
  ]

  if (auth.isAdmin) {
    result.push({
      title: '平台',
      items: [{ path: '/admin/dashboard', label: '管理后台', icon: 'Monitor', names: [] }],
    })
  }
  return result
})

function isActive(item: NavItem): boolean {
  if (item.path === '/admin/dashboard' || item.path.startsWith('/admin')) {
    return route.path.startsWith('/admin')
  }
  const name = typeof route.name === 'string' ? route.name : ''
  if (item.names.includes(name)) return true
  // 动态参数兜底（路由名缺失时按前缀）
  return item.path !== '/' && route.path.startsWith(item.path + '/')
}
</script>

<template>
  <nav class="ig-sidenav" :class="{ 'is-collapsed': collapsed }">
    <template v-for="group in groups" :key="group.title">
      <p v-if="!collapsed" class="ig-sidenav__group">{{ group.title }}</p>
      <div v-else class="ig-sidenav__divider" />
      <RouterLink
        v-for="item in group.items"
        :key="item.label + item.path"
        :to="item.path"
        class="ig-nav__item"
        :class="{ 'is-active': isActive(item) }"
        :title="collapsed ? item.label : undefined"
        @click="emit('navigate')"
      >
        <el-icon class="ig-nav__ic" :size="17"><component :is="item.icon" /></el-icon>
        <span v-if="!collapsed" class="ig-nav__label">{{ item.label }}</span>
        <el-badge
          v-if="!collapsed && item.badge"
          :value="item.badge?.() || 0"
          :hidden="!(item.badge?.() || 0)"
          :max="99"
          class="ig-nav__badge"
        />
        <span v-if="collapsed && item.badge && item.badge() > 0" class="ig-nav__dot" />
      </RouterLink>
    </template>
  </nav>
</template>

<style scoped>
.ig-sidenav {
  display: flex;
  flex-direction: column;
  padding: var(--ig-sp-3) var(--ig-sp-2);
  gap: 2px;
}
.ig-sidenav__group {
  margin: var(--ig-sp-3) 0 var(--ig-sp-1);
  padding-left: 10px;
  font-size: 11px;
  font-weight: 650;
  letter-spacing: 0.08em;
  color: var(--ig-ink-400);
  text-transform: uppercase;
}
.ig-sidenav__divider {
  height: 1px;
  margin: var(--ig-sp-3) var(--ig-sp-2);
  background: var(--ig-ink-50);
}
.ig-nav__item {
  position: relative;
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: 9px 12px;
  border-radius: var(--ig-radius);
  color: var(--ig-ink-600);
  font-size: var(--ig-fs-base);
  font-weight: 500;
  transition: background-color var(--ig-dur-fast) var(--ig-ease), color var(--ig-dur-fast) var(--ig-ease);
}
.is-collapsed .ig-nav__item {
  justify-content: center;
  padding: 10px 0;
}
.ig-nav__item:hover {
  background: var(--ig-jade-50);
  color: var(--ig-jade-700);
}
.ig-nav__item.is-active {
  background: var(--ig-jade-50);
  color: var(--ig-jade-700);
  font-weight: 650;
}
.ig-nav__item.is-active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 22%;
  bottom: 22%;
  width: 3px;
  border-radius: 3px;
  background: linear-gradient(180deg, var(--ig-jade-500), var(--ig-jade-400));
}
.ig-nav__ic {
  flex: none;
}
.ig-nav__label {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ig-nav__badge {
  margin-left: auto;
  line-height: 1;
}
.ig-nav__dot {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ig-danger-500);
  box-shadow: 0 0 0 2px var(--ig-card);
}
</style>
