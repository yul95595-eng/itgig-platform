<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Expand, Fold, SwitchButton } from '@element-plus/icons-vue'
import { avatarText } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const notif = useNotificationStore()

const collapsed = ref(window.innerWidth < 1200)
const user = computed(() => auth.user)

const currentTitle = computed(() => (route.meta.title as string | undefined) ?? '')

const SwitchIcon = SwitchButton

async function onCommand(cmd: string) {
  switch (cmd) {
    case 'portal':
      router.push('/')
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
  <div class="ig-admin" :class="{ 'is-collapsed': collapsed }">
    <!-- ============ 暗色侧栏 ============ -->
    <aside class="ig-admin-side">
      <div class="ig-admin-brand">
        <span class="ig-admin-brand__mark">
          <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
            <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Zm0 2.3 6.6 3.7-6.6 3.7-6.6-3.7L12 4.3ZM5 9.2l6 3.4v6.6l-6-3.3V9.2Zm14 0v6.7l-6 3.3v-6.6l6-3.4Z" fill="currentColor" />
          </svg>
        </span>
        <span v-show="!collapsed" class="ig-admin-brand__text">ITGig <b>控制台</b></span>
      </div>

      <el-menu
        class="el-menu--admin"
        :default-active="route.path"
        :collapse="collapsed"
        :collapse-transition="false"
        router
      >
        <el-menu-item index="/admin/dashboard">
          <el-icon><Odometer /></el-icon><template #title>数据看板</template>
        </el-menu-item>
        <el-menu-item index="/admin/requirements">
          <el-icon><Document /></el-icon><template #title>需求审核</template>
        </el-menu-item>
        <el-menu-item index="/admin/users">
          <el-icon><User /></el-icon><template #title>用户管理</template>
        </el-menu-item>
        <el-menu-item index="/admin/realnames">
          <el-icon><Postcard /></el-icon><template #title>实名审核</template>
        </el-menu-item>
        <el-menu-item index="/admin/withdrawals">
          <el-icon><Money /></el-icon><template #title>提现审核</template>
        </el-menu-item>
        <el-menu-item index="/admin/recharge-orders">
          <el-icon><WalletFilled /></el-icon><template #title>充值订单</template>
        </el-menu-item>
        <el-menu-item index="/admin/disputes">
          <el-icon><Flag /></el-icon><template #title>纠纷仲裁</template>
        </el-menu-item>
        <el-menu-item index="/admin/projects">
          <el-icon><Suitcase /></el-icon><template #title>项目查询</template>
        </el-menu-item>
        <el-menu-item index="/admin/transactions">
          <el-icon><DataLine /></el-icon><template #title>流水查询</template>
        </el-menu-item>
        <el-menu-item index="/admin/settings">
          <el-icon><Setting /></el-icon><template #title>平台参数</template>
        </el-menu-item>
      </el-menu>

      <button class="ig-admin-collapse" @click="collapsed = !collapsed">
        <el-icon :size="16"><Expand v-if="collapsed" /><Fold v-else /></el-icon>
        <span v-show="!collapsed">收起菜单</span>
      </button>
    </aside>

    <!-- ============ 主体 ============ -->
    <div class="ig-admin-body">
      <header class="ig-admin-head">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item :to="{ path: '/admin/dashboard' }">管理后台</el-breadcrumb-item>
          <el-breadcrumb-item>{{ currentTitle }}</el-breadcrumb-item>
        </el-breadcrumb>

        <div class="ig-admin-head__right">
          <el-button text @click="router.push('/')">
            <el-icon style="margin-right: 4px"><HomeFilled /></el-icon>返回前台
          </el-button>
          <el-dropdown trigger="click" @command="onCommand">
            <span class="ig-admin-user">
              <span class="ig-avatar is-sm">
                <img v-if="user?.avatarUrl" :src="user.avatarUrl" :alt="user.nickname" />
                <template v-else>{{ avatarText(user?.nickname ?? 'A') }}</template>
              </span>
              <span class="ig-admin-user__name">{{ user?.nickname ?? '管理员' }}</span>
              <el-icon :size="12"><CaretBottom /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="portal" :icon="SwitchIcon">进入用户门户</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="ig-admin-main">
        <router-view v-slot="{ Component }">
          <transition name="ig-fade" mode="out-in">
            <component :is="Component" :key="route.fullPath" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<style scoped>
.ig-admin {
  min-height: 100vh;
  background: var(--ig-admin-bg);
}

/* ---------------- 侧栏 ---------------- */
.ig-admin-side {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  width: var(--ig-sidebar-w);
  z-index: 100;
  display: flex;
  flex-direction: column;
  background: var(--ig-admin-sidebar);
  border-right: 1px solid rgba(255, 255, 255, 0.06);
  transition: width var(--ig-dur) var(--ig-ease);
  overflow: hidden;
}
.ig-admin.is-collapsed .ig-admin-side { width: var(--ig-sidebar-w-collapsed); }

.ig-admin-brand {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-2);
  height: var(--ig-header-h);
  padding: 0 var(--ig-sp-4);
  flex: none;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}
.ig-admin-brand__mark {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  flex: none;
  border-radius: 9px;
  color: #fff;
  background: linear-gradient(135deg, var(--ig-jade-600), var(--ig-jade-400));
}
.ig-admin-brand__text {
  font-size: var(--ig-fs-md);
  font-weight: 700;
  color: var(--ig-admin-text);
  white-space: nowrap;
}
.ig-admin-brand__text b { color: var(--ig-jade-400); }

.ig-admin-side .el-menu {
  flex: 1;
  border-right: none;
  overflow-y: auto;
  overflow-x: hidden;
}

.ig-admin-collapse {
  flex: none;
  display: flex;
  align-items: center;
  gap: var(--ig-sp-2);
  height: 44px;
  padding: 0 var(--ig-sp-5);
  border: none;
  background: transparent;
  color: var(--ig-admin-text-dim);
  font-size: var(--ig-fs-sm);
  cursor: pointer;
  transition: color var(--ig-dur-fast) var(--ig-ease), background-color var(--ig-dur-fast) var(--ig-ease);
}
.ig-admin-collapse:hover { color: var(--ig-admin-text); background: var(--ig-admin-sidebar-hover); }

/* ---------------- 主体 ---------------- */
.ig-admin-body {
  margin-left: var(--ig-sidebar-w);
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  transition: margin-left var(--ig-dur) var(--ig-ease);
}
.ig-admin.is-collapsed .ig-admin-body { margin-left: var(--ig-sidebar-w-collapsed); }

.ig-admin-head {
  position: sticky;
  top: 0;
  z-index: 90;
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: var(--ig-header-h);
  padding: 0 var(--ig-sp-6);
  background: rgba(18, 32, 28, 0.9);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
}
.ig-admin-head :deep(.el-breadcrumb__inner),
.ig-admin-head :deep(.el-breadcrumb__separator) {
  color: var(--ig-admin-text-dim);
}
.ig-admin-head :deep(.el-breadcrumb__inner a:hover),
.ig-admin-head :deep(.el-breadcrumb__inner.is-link:hover) {
  color: var(--ig-jade-400);
}
.ig-admin-head :deep(.el-breadcrumb__item:last-child .el-breadcrumb__inner) {
  color: var(--ig-admin-text);
  font-weight: 600;
}
.ig-admin-head__right {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
}
.ig-admin-head__right :deep(.el-button.is-text) {
  color: var(--ig-admin-text-dim);
}
.ig-admin-head__right :deep(.el-button.is-text:hover) {
  color: var(--ig-jade-400);
  background: var(--ig-admin-sidebar-hover);
}

.ig-admin-user {
  display: inline-flex;
  align-items: center;
  gap: var(--ig-sp-2);
  padding: 4px 10px 4px 4px;
  border-radius: var(--ig-radius-pill);
  cursor: pointer;
  outline: none;
  color: var(--ig-admin-text);
  transition: background-color var(--ig-dur-fast) var(--ig-ease);
}
.ig-admin-user:hover { background: var(--ig-admin-sidebar-hover); }
.ig-admin-user__name {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: var(--ig-fs-sm);
  font-weight: 600;
}

.ig-admin-main {
  flex: 1;
  padding: var(--ig-sp-6);
}

@media (max-width: 767.98px) {
  .ig-admin-side { width: var(--ig-sidebar-w-collapsed); }
  .ig-admin-body { margin-left: var(--ig-sidebar-w-collapsed); }
  .ig-admin-brand__text,
  .ig-admin-collapse span,
  .ig-admin-user__name { display: none; }
  .ig-admin-main { padding: var(--ig-sp-4); }
  .ig-admin-head { padding: 0 var(--ig-sp-4); }
}
</style>
