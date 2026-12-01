<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { myProjects } from '@/api/projects'
import { PROJECT_STATUS_LABELS, projectStatusTag } from '@/utils/labels'
import { formatPoints, avatarText } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePointStore } from '@/stores/point'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import type { ProjectStatus, ProjectView } from '@/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const point = usePointStore()

type RoleView = 'client' | 'developer'

const initialRole: RoleView =
  route.query.role === 'developer' ? 'developer'
    : route.query.role === 'client' ? 'client'
      : auth.isClient ? 'client' : 'developer'

const role = ref<RoleView>(initialRole)
const status = ref<ProjectStatus | ''>('')
const page = ref(0)
const size = ref(10)
const loading = ref(true)
const items = ref<ProjectView[]>([])
const total = ref(0)

const STATUS_TABS: { value: ProjectStatus | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'PENDING_FUNDING', label: PROJECT_STATUS_LABELS.PENDING_FUNDING },
  { value: 'IN_PROGRESS', label: PROJECT_STATUS_LABELS.IN_PROGRESS },
  { value: 'DELIVERED', label: PROJECT_STATUS_LABELS.DELIVERED },
  { value: 'REVISION', label: PROJECT_STATUS_LABELS.REVISION },
  { value: 'DISPUTED', label: PROJECT_STATUS_LABELS.DISPUTED },
  { value: 'COMPLETED', label: PROJECT_STATUS_LABELS.COMPLETED },
  { value: 'CANCELLED', label: PROJECT_STATUS_LABELS.CANCELLED },
]

async function load() {
  loading.value = true
  try {
    const res = await myProjects({ role: role.value, status: status.value || undefined, page: page.value, size: size.value })
    items.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function switchRole(v: RoleView) {
  role.value = v
  page.value = 0
  void load()
}

function switchStatus(v: ProjectStatus | '') {
  status.value = v
  page.value = 0
  void load()
}

/** 对方视角展示 */
function peerOf(p: ProjectView) {
  return role.value === 'client' ? p.developer : p.client
}

onMounted(load)
</script>

<template>
  <div class="ig-page myproj">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">我的项目</h1>
        <p class="ig-page-head__sub">按身份查看协作项目，进入工作台推进托管、交付与结算</p>
      </div>
    </div>

    <div class="myproj__roles ig-card">
      <el-radio-group :model-value="role" @update:model-value="(v: any) => switchRole(v)">
        <el-radio-button v-if="auth.isClient" value="client">作为需求方（发包）</el-radio-button>
        <el-radio-button v-if="auth.isDeveloper" value="developer">作为开发者（接单）</el-radio-button>
        <el-radio-button v-if="!auth.isClient && !auth.isDeveloper" :value="role">{{ role === 'client' ? '作为需求方' : '作为开发者' }}</el-radio-button>
      </el-radio-group>
    </div>

    <el-tabs :model-value="status" class="myproj__tabs" @update:model-value="(v: any) => switchStatus(v)">
      <el-tab-pane v-for="t in STATUS_TABS" :key="t.value" :label="t.label" :name="t.value" />
    </el-tabs>

    <div v-if="loading" class="myproj__list">
      <el-skeleton v-for="i in 3" :key="i" animated class="ig-card pcard pcard--skel">
        <template #template>
          <el-skeleton-item variant="h3" style="width: 50%" />
          <el-skeleton-item variant="text" style="margin-top: 12px" />
          <el-skeleton-item variant="text" style="margin-top: 10px; width: 60%" />
        </template>
      </el-skeleton>
    </div>

    <div v-else-if="items.length" class="myproj__list">
      <article v-for="p in items" :key="p.id" class="pcard ig-card ig-card--hover" @click="router.push(`/projects/${p.id}`)">
        <div class="pcard__head">
          <div class="pcard__title-line">
            <span class="pcard__no">{{ p.projectNo }}</span>
            <h3 class="pcard__title ig-ellipsis">{{ p.title }}</h3>
          </div>
          <StatusTag :label="p.statusLabel" :type="projectStatusTag(p.status)" dot />
        </div>

        <div class="pcard__body">
          <div class="pcard__peer">
            <span class="ig-avatar is-sm">
              <img v-if="peerOf(p).avatarUrl" :src="peerOf(p).avatarUrl ?? undefined" :alt="peerOf(p).nickname" />
              <template v-else>{{ avatarText(peerOf(p).nickname) }}</template>
            </span>
            <span class="pcard__peer-name">{{ peerOf(p).nickname }}</span>
            <span class="pcard__peer-role">{{ role === 'client' ? '接单开发者' : '需求客户' }}</span>
          </div>
          <div class="pcard__facts">
            <span class="pcard__fact" :title="`折算参考 ${point.cnyText(p.agreedPrice)}`"><i>成交价（点）</i><b class="ig-money">{{ formatPoints(p.agreedPrice) }}</b></span>
            <span class="pcard__fact" :title="`折算参考 ${point.cnyText(p.developerIncome ?? 0)}`"><i>开发者到手（点）</i><b class="ig-money ig-money--in">{{ formatPoints(p.developerIncome) }}</b></span>
            <span v-if="p.fundedAt" class="pcard__fact" :title="`折算参考 ${point.cnyText(p.escrowAmount ?? 0)}`"><i>已托管（点）</i><b class="ig-money">{{ formatPoints(p.escrowAmount) }}</b></span>
          </div>
        </div>

        <div class="pcard__foot">
          <div v-if="p.status === 'IN_PROGRESS'" class="pcard__progress">
            <el-progress :percentage="p.progress" :stroke-width="8" class="pcard__bar" />
          </div>
          <span v-else-if="p.milestoneNote" class="pcard__milestone ig-ellipsis">{{ p.milestoneNote }}</span>
          <span v-else class="pcard__time">创建于 <TimeText :value="p.createdAt" /></span>
          <el-button size="small" round type="primary" plain class="pcard__go" @click.stop="router.push(`/projects/${p.id}`)">
            进入工作台
          </el-button>
        </div>
      </article>
      <Pagination :page="page" :size="size" :total="total" @update:page="(v) => { page = v; load() }" />
    </div>

    <EmptyState v-else text="该状态下暂无项目" hint="投标中选或客户选标后，项目会自动出现在这里" icon="Briefcase" />
  </div>
</template>

<style scoped>
.myproj__roles { padding: var(--ig-sp-3) var(--ig-sp-4); margin-bottom: var(--ig-sp-3); width: fit-content; }
.myproj__tabs { margin-bottom: var(--ig-sp-2); }
.myproj__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.pcard { padding: var(--ig-sp-4); cursor: pointer; display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.pcard--skel { cursor: default; display: block; }
.pcard__head { display: flex; align-items: center; justify-content: space-between; gap: var(--ig-sp-2); }
.pcard__title-line { display: flex; align-items: center; gap: var(--ig-sp-2); min-width: 0; }
.pcard__no { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); font-family: ui-monospace, monospace; flex-shrink: 0; }
.pcard__title { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); min-width: 0; }
.pcard__body { display: flex; align-items: center; justify-content: space-between; gap: var(--ig-sp-4); flex-wrap: wrap; }
.pcard__peer { display: flex; align-items: center; gap: var(--ig-sp-2); }
.pcard__peer-name { font-size: var(--ig-fs-sm); font-weight: 600; color: var(--ig-ink-700); }
.pcard__peer-role { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.pcard__facts { display: flex; gap: var(--ig-sp-6); flex-wrap: wrap; }
.pcard__fact { display: flex; flex-direction: column; gap: 2px; }
.pcard__fact i { font-style: normal; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.pcard__fact b { font-size: var(--ig-fs-sm); }
.pcard__foot { display: flex; align-items: center; gap: var(--ig-sp-4); border-top: 1px dashed var(--ig-ink-100); padding-top: var(--ig-sp-3); }
.pcard__progress { flex: 1; min-width: 0; }
.pcard__bar { width: 100%; }
.pcard__milestone, .pcard__time { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); flex: 1; min-width: 0; }
.pcard__go { flex-shrink: 0; }
@media (max-width: 767.98px) {
  .pcard__facts { gap: var(--ig-sp-4); }
}
</style>
