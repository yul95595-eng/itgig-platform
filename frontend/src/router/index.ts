import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import type { Role } from '@/types'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    requiresAuth?: boolean
    /** 满足其一即可访问 */
    roles?: Role[]
    guest?: boolean
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/auth/LoginView.vue'),
    meta: { title: '登录', guest: true },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('@/views/auth/RegisterView.vue'),
    meta: { title: '注册', guest: true },
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true, roles: ['ADMIN'] },
    redirect: '/admin/dashboard',
    children: [
      { path: 'dashboard', name: 'admin-dashboard', component: () => import('@/views/admin/DashboardView.vue'), meta: { title: '数据看板' } },
      { path: 'requirements', name: 'admin-requirements', component: () => import('@/views/admin/RequirementAuditView.vue'), meta: { title: '需求审核' } },
      { path: 'users', name: 'admin-users', component: () => import('@/views/admin/UsersView.vue'), meta: { title: '用户管理' } },
      { path: 'realnames', name: 'admin-realnames', component: () => import('@/views/admin/RealnameAuditView.vue'), meta: { title: '实名审核' } },
      { path: 'withdrawals', name: 'admin-withdrawals', component: () => import('@/views/admin/WithdrawAuditView.vue'), meta: { title: '提现审核' } },
      { path: 'recharge-orders', name: 'admin-recharge-orders', component: () => import('@/views/admin/RechargeOrdersView.vue'), meta: { title: '充值订单' } },
      { path: 'disputes', name: 'admin-disputes', component: () => import('@/views/admin/DisputeArbitrationView.vue'), meta: { title: '纠纷仲裁' } },
      { path: 'projects', name: 'admin-projects', component: () => import('@/views/admin/AdminProjectsView.vue'), meta: { title: '项目查询' } },
      { path: 'transactions', name: 'admin-transactions', component: () => import('@/views/admin/AdminTransactionsView.vue'), meta: { title: '流水查询' } },
      { path: 'settings', name: 'admin-settings', component: () => import('@/views/admin/PlatformSettingsView.vue'), meta: { title: '平台参数' } },
    ],
  },
  {
    path: '/',
    component: () => import('@/layouts/PortalLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/HomeView.vue'), meta: { title: '首页' } },
      { path: 'requirements', name: 'requirement-hall', component: () => import('@/views/requirements/HallView.vue'), meta: { title: '需求大厅' } },
      { path: 'requirements/new', name: 'requirement-publish', component: () => import('@/views/requirements/PublishView.vue'), meta: { title: '发布需求', requiresAuth: true, roles: ['CLIENT'] } },
      { path: 'requirements/:id/edit', name: 'requirement-edit', component: () => import('@/views/requirements/PublishView.vue'), meta: { title: '编辑需求', requiresAuth: true, roles: ['CLIENT'] } },
      { path: 'requirements/:id', name: 'requirement-detail', component: () => import('@/views/requirements/DetailView.vue'), meta: { title: '需求详情' } },
      { path: 'me/requirements', name: 'my-requirements', component: () => import('@/views/requirements/MyRequirementsView.vue'), meta: { title: '我的需求', requiresAuth: true, roles: ['CLIENT'] } },
      { path: 'developers', name: 'developer-market', component: () => import('@/views/developers/MarketView.vue'), meta: { title: '开发者市场' } },
      { path: 'developers/:id', name: 'developer-profile', component: () => import('@/views/developers/ProfileView.vue'), meta: { title: '开发者主页' } },
      { path: 'proposals', name: 'my-proposals', component: () => import('@/views/proposals/MyProposalsView.vue'), meta: { title: '我的投标', requiresAuth: true, roles: ['DEVELOPER'] } },
      { path: 'projects', name: 'my-projects', component: () => import('@/views/projects/MyProjectsView.vue'), meta: { title: '我的项目', requiresAuth: true } },
      { path: 'projects/:id', name: 'project-workbench', component: () => import('@/views/projects/WorkbenchView.vue'), meta: { title: '项目工作台', requiresAuth: true } },
      { path: 'projects/:id/review', name: 'project-review', component: () => import('@/views/projects/ReviewSubmitView.vue'), meta: { title: '提交评价', requiresAuth: true } },
      { path: 'wallet', name: 'wallet', component: () => import('@/views/wallet/WalletView.vue'), meta: { title: '我的钱包', requiresAuth: true } },
      { path: 'growth', name: 'growth', component: () => import('@/views/growth/GrowthView.vue'), meta: { title: '我的等级', requiresAuth: true } },
      { path: 'messages', name: 'messages', component: () => import('@/views/messages/MessagesView.vue'), meta: { title: '消息中心', requiresAuth: true } },
      { path: 'chat/:id', name: 'chat-conversation', component: () => import('@/views/messages/MessagesView.vue'), meta: { title: '消息中心', requiresAuth: true } },
      { path: 'notifications', name: 'notifications', component: () => import('@/views/notifications/NotificationsView.vue'), meta: { title: '通知中心', requiresAuth: true } },
      { path: 'profile', name: 'profile', component: () => import('@/views/profile/ProfileView.vue'), meta: { title: '个人中心', requiresAuth: true } },
      { path: 'settings', name: 'settings', component: () => import('@/views/profile/SettingsView.vue'), meta: { title: '账号设置', requiresAuth: true } },
    ],
  },
  { path: '/404', name: 'not-found', component: () => import('@/views/NotFoundView.vue'), meta: { title: '页面不存在' } },
  { path: '/:pathMatch(.*)*', redirect: '/404' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: (to, from, saved) => saved ?? { top: 0 },
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  // 已有 token 但未拉取过用户信息：先补齐（失败由拦截器清理）
  if (auth.token && !auth.bootstrapped) {
    try {
      await auth.fetchMe()
    } catch {
      auth.clear()
    }
  }

  const needAuth = to.matched.some((r) => r.meta.requiresAuth)
  if (needAuth && !auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const roles = to.matched.flatMap((r) => r.meta.roles ?? [])
  if (roles.length && auth.isLoggedIn) {
    if (!roles.some((role) => auth.roles.includes(role))) {
      return auth.isAdmin ? '/admin/dashboard' : '/'
    }
  }

  // 已登录访问登录/注册页 → 回首页
  if (to.meta.guest && auth.isLoggedIn) {
    return typeof to.query.redirect === 'string' ? (to.query.redirect as string) : '/'
  }

  return true
})

router.afterEach((to) => {
  const t = to.matched.map((r) => r.meta.title).filter(Boolean).pop()
  document.title = t ? `${t} · ITGig 智接` : 'ITGig 智接 · IT众包接单交易平台'
})

export default router
