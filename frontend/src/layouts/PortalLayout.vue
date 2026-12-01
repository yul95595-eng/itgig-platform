<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Monitor, Setting, SwitchButton, User } from '@element-plus/icons-vue'
import { avatarText, formatPoints } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePointStore } from '@/stores/point'
import { useNotificationStore } from '@/stores/notification'
import { useUiStore } from '@/stores/ui'
import LevelBadge from '@/components/common/LevelBadge.vue'
import PortalSideNav from '@/components/portal/PortalSideNav.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const point = usePointStore()
const notif = useNotificationStore()
const ui = useUiStore()

// el-dropdown-item 的 :icon 需要组件引用
const UserIcon = User
const SettingIcon = Setting
const MonitorIcon = Monitor
const SwitchButtonIcon = SwitchButton

const user = computed(() => auth.user)
const showSwitch = computed(() => auth.isClient && auth.isDeveloper)

const walletText = computed(() => {
  const b = user.value?.balance
  return b === null || b === undefined ? null : formatPoints(b)
})

const walletCnyTip = computed(() => {
  const b = user.value?.balance
  return b === null || b === undefined ? '' : `折算参考 ${point.cnyText(b)}`
})

function onIdentity(id: 'CLIENT' | 'DEVELOPER') {
  if (auth.effectiveIdentity === id) return
  auth.switchIdentity(id)
  // 切换身份后回到该视角首页，避免停留在对方专属页面
  router.push('/')
}

async function onCommand(cmd: string) {
  switch (cmd) {
    case 'profile':
      router.push('/profile')
      break
    case 'settings':
      router.push('/settings')
      break
    case 'admin':
      router.push('/admin/dashboard')
      break
    case 'logout':
      await auth.logout()
      notif.resetMessages()
      ElMessage.success('已退出登录')
      router.push('/login')
      break
  }
}
</script>

<template>
  <div class="ig-portal">
    <!-- ================= 顶栏 ================= -->
    <header class="ig-header">
      <div class="ig-header__left">
        <button class="ig-hamb ig-hide-desktop" aria-label="打开菜单" @click="ui.setDrawer(true)">
          <el-icon :size="20"><Expand /></el-icon>
        </button>
        <button
          class="ig-hamb ig-hide-mobile"
          :class="{ 'is-hidden-xs': ui.isMobile }"
          aria-label="折叠侧栏"
          @click="ui.toggleSidebar()"
        >
          <el-icon :size="18"><Fold v-if="!ui.sidebarCollapsed" /><Expand v-else /></el-icon>
        </button>
        <RouterLink to="/" class="ig-logo">
          <span class="ig-logo__mark">
            <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">
              <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Zm0 2.3 6.6 3.7-6.6 3.7-6.6-3.7L12 4.3ZM5 9.2l6 3.4v6.6l-6-3.3V9.2Zm14 0v6.7l-6 3.3v-6.6l6-3.4Z" fill="currentColor" />
            </svg>
          </span>
          <span class="ig-logo__text">ITGig <b>智接</b></span>
        </RouterLink>
      </div>

      <div class="ig-header__center ig-hide-mobile">
        <!-- 双身份切换器 -->
        <div v-if="showSwitch" class="ig-idt">
          <button :class="{ 'is-on': auth.effectiveIdentity === 'CLIENT' }" @click="onIdentity('CLIENT')">
            <el-icon :size="14"><Briefcase /></el-icon>需求方
          </button>
          <button :class="{ 'is-on': auth.effectiveIdentity === 'DEVELOPER' }" @click="onIdentity('DEVELOPER')">
            <el-icon :size="14"><Tools /></el-icon>接单方
          </button>
        </div>
      </div>

      <div class="ig-header__right">
        <template v-if="auth.isLoggedIn && user">
          <!-- 钱包余额（资源点） -->
          <RouterLink v-if="walletText" to="/wallet" class="ig-wallet-chip ig-hide-mobile" :title="walletCnyTip">
            <el-icon :size="14"><Wallet /></el-icon>
            <span class="ig-money">{{ walletText }}</span>
          </RouterLink>

          <!-- 等级徽章 -->
          <RouterLink to="/growth" class="ig-head-level ig-hide-mobile">
            <LevelBadge :level="user.level" :name="user.levelName" size="small" />
          </RouterLink>

          <!-- 消息 -->
          <RouterLink to="/messages" class="ig-icon-btn" aria-label="消息中心">
            <el-badge :value="notif.unreadMessages" :hidden="!notif.unreadMessages" :max="99">
              <el-icon :size="19"><ChatDotRound /></el-icon>
            </el-badge>
          </RouterLink>

          <!-- 通知 -->
          <RouterLink to="/notifications" class="ig-icon-btn" aria-label="通知中心">
            <el-badge :value="notif.unreadNotifications" :hidden="!notif.unreadNotifications" :max="99">
              <el-icon :size="19"><Bell /></el-icon>
            </el-badge>
          </RouterLink>

          <!-- 用户菜单 -->
          <el-dropdown trigger="click" @command="onCommand">
            <span class="ig-user-btn">
              <span class="ig-avatar is-sm">
                <img v-if="user.avatarUrl" :src="user.avatarUrl" :alt="user.nickname" />
                <template v-else>{{ avatarText(user.nickname) }}</template>
              </span>
              <span class="ig-user-btn__name ig-hide-mobile">{{ user.nickname }}</span>
              <el-icon :size="12" class="ig-hide-mobile"><CaretBottom /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile" :icon="UserIcon">个人中心</el-dropdown-item>
                <el-dropdown-item command="settings" :icon="SettingIcon">账号设置</el-dropdown-item>
                <el-dropdown-item v-if="auth.isAdmin" command="admin" :icon="MonitorIcon">管理后台</el-dropdown-item>
                <el-dropdown-item command="logout" :icon="SwitchButtonIcon" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
        <template v-else>
          <el-button text class="ig-guest-btn" @click="router.push('/login')">登录</el-button>
          <el-button type="primary" round @click="router.push('/register')">免费注册</el-button>
        </template>
      </div>
    </header>

    <!-- ================= 侧栏（桌面） ================= -->
    <aside class="ig-sidebar" :class="{ 'is-collapsed': ui.sidebarCollapsed }">
      <PortalSideNav :collapsed="ui.sidebarCollapsed" />
    </aside>

    <!-- ================= 抽屉（移动） ================= -->
    <el-drawer
      :model-value="ui.mobileDrawer"
      direction="ltr"
      size="272px"
      :with-header="false"
      class="ig-drawer"
      @update:model-value="ui.setDrawer(!!$event)"
    >
      <div class="ig-drawer__head">
        <RouterLink to="/" class="ig-logo" @click="ui.setDrawer(false)">
          <span class="ig-logo__mark">
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
              <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Zm0 2.3 6.6 3.7-6.6 3.7-6.6-3.7L12 4.3ZM5 9.2l6 3.4v6.6l-6-3.3V9.2Zm14 0v6.7l-6 3.3v-6.6l6-3.4Z" fill="currentColor" />
            </svg>
          </span>
          <span class="ig-logo__text">ITGig <b>智接</b></span>
        </RouterLink>
      </div>
      <div v-if="showSwitch" class="ig-idt ig-drawer__idt">
        <button :class="{ 'is-on': auth.effectiveIdentity === 'CLIENT' }" @click="onIdentity('CLIENT')">需求方</button>
        <button :class="{ 'is-on': auth.effectiveIdentity === 'DEVELOPER' }" @click="onIdentity('DEVELOPER')">接单方</button>
      </div>
      <PortalSideNav @navigate="ui.setDrawer(false)" />
    </el-drawer>

    <!-- ================= 主内容 ================= -->
    <main class="ig-main" :class="{ 'is-collapsed': ui.sidebarCollapsed }">
      <router-view v-slot="{ Component }">
        <transition name="ig-fade" mode="out-in">
          <component :is="Component" :key="route.fullPath" />
        </transition>
      </router-view>
      <footer class="ig-footer ig-hide-mobile">
        ITGig 智接 · IT众包接单交易平台 —— 毕业设计演示项目，充值为沙箱模拟，不产生真实资金流转
      </footer>
    </main>
  </div>
</template>

<style scoped>
.ig-portal {
  min-height: 100vh;
}

/* ---------------- 顶栏 ---------------- */
.ig-header {
  position: fixed;
  inset: 0 0 auto 0;
  height: var(--ig-header-h);
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--ig-sp-4);
  padding: 0 var(--ig-sp-5);
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--ig-ink-100);
}
.ig-header__left {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  min-width: 0;
}
.ig-header__center {
  flex: 1;
  display: flex;
  justify-content: center;
}
.ig-header__right {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
}
.ig-hamb {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: none;
  border-radius: var(--ig-radius);
  background: transparent;
  color: var(--ig-ink-600);
  cursor: pointer;
  transition: background-color var(--ig-dur-fast) var(--ig-ease);
}
.ig-hamb:hover { background: var(--ig-ink-50); }
.ig-hamb.is-hidden-xs { display: none; }

.ig-logo {
  display: inline-flex;
  align-items: center;
  gap: var(--ig-sp-2);
  color: var(--ig-ink-900);
}
.ig-logo__mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  color: #fff;
  background: linear-gradient(135deg, var(--ig-jade-600), var(--ig-jade-400));
  box-shadow: 0 2px 6px rgba(22, 135, 111, 0.35);
}
.ig-logo__text {
  font-size: var(--ig-fs-lg);
  font-weight: 700;
  letter-spacing: 0.01em;
  white-space: nowrap;
}
.ig-logo__text b { color: var(--ig-jade-600); }

/* 身份切换胶囊 */
.ig-idt {
  display: inline-flex;
  padding: 3px;
  gap: 3px;
  border-radius: var(--ig-radius-pill);
  background: var(--ig-ink-50);
  border: 1px solid var(--ig-ink-100);
}
.ig-idt button {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: none;
  cursor: pointer;
  padding: 5px 16px;
  border-radius: var(--ig-radius-pill);
  font-size: var(--ig-fs-sm);
  font-weight: 600;
  color: var(--ig-ink-500);
  background: transparent;
  transition: all var(--ig-dur-fast) var(--ig-ease);
}
.ig-idt button.is-on {
  background: var(--ig-card);
  color: var(--ig-jade-700);
  box-shadow: var(--ig-shadow-xs);
}

.ig-wallet-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: var(--ig-radius-pill);
  background: rgba(217, 142, 43, 0.08);
  border: 1px solid rgba(217, 142, 43, 0.22);
  color: var(--ig-accent-deep);
  font-size: var(--ig-fs-sm);
  font-weight: 600;
  transition: background-color var(--ig-dur-fast) var(--ig-ease);
}
.ig-wallet-chip:hover { background: rgba(217, 142, 43, 0.14); color: var(--ig-accent-deep); }

.ig-head-level { line-height: 1; }
.ig-head-level:hover :deep(.ig-level-badge) { filter: brightness(0.94); }

.ig-icon-btn {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: var(--ig-radius);
  color: var(--ig-ink-600);
  transition: background-color var(--ig-dur-fast) var(--ig-ease), color var(--ig-dur-fast) var(--ig-ease);
}
.ig-icon-btn:hover { background: var(--ig-jade-50); color: var(--ig-jade-600); }

.ig-user-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--ig-sp-2);
  padding: 4px 8px 4px 4px;
  border-radius: var(--ig-radius-pill);
  cursor: pointer;
  color: var(--ig-ink-700);
  outline: none;
  transition: background-color var(--ig-dur-fast) var(--ig-ease);
}
.ig-user-btn:hover { background: var(--ig-ink-50); }
.ig-user-btn__name {
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--ig-fs-sm);
  font-weight: 600;
}
.ig-guest-btn { font-weight: 600; }

/* ---------------- 侧栏 ---------------- */
.ig-sidebar {
  position: fixed;
  top: var(--ig-header-h);
  bottom: 0;
  left: 0;
  width: var(--ig-sidebar-w);
  z-index: 90;
  background: var(--ig-card);
  border-right: 1px solid var(--ig-ink-100);
  overflow-y: auto;
  overflow-x: hidden;
  transition: width var(--ig-dur) var(--ig-ease);
}
.ig-sidebar.is-collapsed { width: var(--ig-sidebar-w-collapsed); }

/* ---------------- 主区 ---------------- */
.ig-main {
  margin-left: var(--ig-sidebar-w);
  padding-top: var(--ig-header-h);
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  transition: margin-left var(--ig-dur) var(--ig-ease);
}
.ig-main.is-collapsed { margin-left: var(--ig-sidebar-w-collapsed); }
.ig-main > *:not(.ig-footer) { flex: none; }
.ig-footer {
  margin-top: auto;
  padding: var(--ig-sp-5);
  text-align: center;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
  border-top: 1px solid var(--ig-ink-50);
}

/* ---------------- 抽屉 ---------------- */
.ig-drawer :deep(.el-drawer__body) {
  padding: 0;
  display: flex;
  flex-direction: column;
}
.ig-drawer__head {
  padding: var(--ig-sp-4);
  border-bottom: 1px solid var(--ig-ink-100);
}
.ig-drawer__idt {
  margin: var(--ig-sp-3) var(--ig-sp-4) 0;
  justify-content: stretch;
}
.ig-drawer__idt button { flex: 1; justify-content: center; }

/* ---------------- 响应式 ---------------- */
@media (max-width: 767.98px) {
  .ig-header { padding: 0 var(--ig-sp-3); }
  .ig-sidebar { display: none; }
  .ig-main { margin-left: 0 !important; }
  .ig-logo__text { font-size: var(--ig-fs-md); }
}
</style>
