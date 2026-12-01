<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { myProposals, withdrawProposal } from '@/api/proposals'
import { PROPOSAL_STATUS_LABELS, proposalStatusTag } from '@/utils/labels'
import EmptyState from '@/components/common/EmptyState.vue'
import PointsText from '@/components/common/PointsText.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import type { ProposalStatus, ProposalView } from '@/types'

const router = useRouter()

const TABS: { value: ProposalStatus | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'SUBMITTED', label: PROPOSAL_STATUS_LABELS.SUBMITTED },
  { value: 'ACCEPTED', label: PROPOSAL_STATUS_LABELS.ACCEPTED },
  { value: 'REJECTED', label: PROPOSAL_STATUS_LABELS.REJECTED },
  { value: 'WITHDRAWN', label: PROPOSAL_STATUS_LABELS.WITHDRAWN },
]

const status = ref<ProposalStatus | ''>('')
const page = ref(0)
const size = ref(10)
const loading = ref(true)
const items = ref<ProposalView[]>([])
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const res = await myProposals({ status: status.value || undefined, page: page.value, size: size.value })
    items.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function switchTab(v: ProposalStatus | '') {
  status.value = v
  page.value = 0
  void load()
}

async function onWithdraw(p: ProposalView) {
  try {
    await ElMessageBox.confirm(`确认撤回对《${p.requirementTitle}》的投标？`, '撤回投标', { type: 'warning' })
  } catch {
    return
  }
  try {
    await withdrawProposal(p.id)
    ElMessage.success('已撤回投标')
    void load()
  } catch {
    /* ignore */
  }
}

onMounted(load)
</script>

<template>
  <div class="ig-page myprop">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">我的投标</h1>
        <p class="ig-page-head__sub">跟踪投标结果；中选后前往项目工作台推进交付</p>
      </div>
      <el-button type="primary" round @click="router.push('/requirements')">
        <el-icon style="margin-right: 6px"><Search /></el-icon>逛需求大厅
      </el-button>
    </div>

    <el-tabs :model-value="status" class="myprop__tabs" @update:model-value="(v: any) => switchTab(v)">
      <el-tab-pane v-for="t in TABS" :key="t.value" :label="t.label" :name="t.value" />
    </el-tabs>

    <div v-if="loading" class="myprop__list">
      <el-skeleton v-for="i in 4" :key="i" animated class="ig-card myprop__row myprop__row--skel">
        <template #template>
          <el-skeleton-item variant="h3" style="width: 45%" />
          <el-skeleton-item variant="text" style="margin-top: 12px; width: 65%" />
        </template>
      </el-skeleton>
    </div>

    <div v-else-if="items.length" class="myprop__list">
      <article v-for="p in items" :key="p.id" class="ig-card myprop__row" :class="{ 'myprop__row--win': p.status === 'ACCEPTED' }">
        <div class="myprop__main">
          <div class="myprop__title-line" @click="router.push(`/requirements/${p.requirementId}`)">
            <h3 class="myprop__title ig-ellipsis">{{ p.requirementTitle }}</h3>
            <StatusTag :label="p.statusLabel" :type="proposalStatusTag(p.status)" size="small" dot />
          </div>
          <p class="myprop__letter ig-clamp-2">{{ p.coverLetter }}</p>
          <div class="myprop__meta">
            <PointsText :value="p.price" accent />
            <span><el-icon><Clock /></el-icon>{{ p.deliveryDays }} 天交付</span>
            <span>投标于 <TimeText :value="p.createdAt" /></span>
            <span v-if="p.decidedAt">结果于 {{ p.decidedAt.slice(0, 16).replace('T', ' ') }}</span>
          </div>
        </div>
        <div class="myprop__acts">
          <el-button v-if="p.status === 'SUBMITTED'" size="small" round type="danger" plain @click="onWithdraw(p)">撤回</el-button>
          <el-button
            v-if="p.status === 'ACCEPTED'"
            size="small"
            round
            type="primary"
            @click="router.push('/projects?role=developer')"
          >进入项目</el-button>
          <el-button size="small" text type="primary" @click="router.push(`/requirements/${p.requirementId}`)">查看需求</el-button>
        </div>
      </article>
      <Pagination :page="page" :size="size" :total="total" @update:page="(v) => { page = v; load() }" />
    </div>

    <EmptyState v-else text="该状态下暂无投标记录" hint="去需求大厅物色一单，展示你的方案" icon="Tickets">
      <template #action>
        <el-button type="primary" round @click="router.push('/requirements')">去投标</el-button>
      </template>
    </EmptyState>
  </div>
</template>

<style scoped>
.myprop__tabs { margin-bottom: var(--ig-sp-2); }
.myprop__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.myprop__row { display: flex; gap: var(--ig-sp-4); padding: var(--ig-sp-4); align-items: center; }
.myprop__row--skel { display: block; }
.myprop__row--win { border-color: var(--ig-jade-500); background: var(--ig-jade-50); }
.myprop__main { flex: 1; min-width: 0; }
.myprop__title-line { display: flex; align-items: center; gap: var(--ig-sp-2); cursor: pointer; }
.myprop__title { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); min-width: 0; }
.myprop__title-line:hover .myprop__title { color: var(--ig-primary); }
.myprop__letter { margin: var(--ig-sp-2) 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.6; }
.myprop__meta { display: flex; align-items: center; gap: var(--ig-sp-4); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); flex-wrap: wrap; }
.myprop__meta span { display: inline-flex; align-items: center; gap: 4px; }
.myprop__acts { display: flex; flex-direction: column; gap: var(--ig-sp-2); flex-shrink: 0; }
@media (max-width: 767.98px) {
  .myprop__row { flex-direction: column; align-items: stretch; }
  .myprop__acts { flex-direction: row; }
}
</style>
