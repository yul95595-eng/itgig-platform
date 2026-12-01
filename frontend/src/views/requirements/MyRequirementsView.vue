<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelRequirement, myRequirements, requirementProposals } from '@/api/requirements'
import { acceptProposal, rejectProposal } from '@/api/proposals'
import { openConversation } from '@/api/chat'
import { REQUIREMENT_STATUS_LABELS, proposalStatusTag, requirementStatusTag } from '@/utils/labels'
import { formatPointBudget, formatPoints } from '@/utils/format'
import EmptyState from '@/components/common/EmptyState.vue'
import PointsText from '@/components/common/PointsText.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'
import type { RequirementStatus, RequirementView, ProposalView } from '@/types'

const router = useRouter()

const STATUS_TABS: { value: RequirementStatus | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'PENDING_REVIEW', label: REQUIREMENT_STATUS_LABELS.PENDING_REVIEW },
  { value: 'OPEN', label: REQUIREMENT_STATUS_LABELS.OPEN },
  { value: 'ASSIGNED', label: REQUIREMENT_STATUS_LABELS.ASSIGNED },
  { value: 'COMPLETED', label: REQUIREMENT_STATUS_LABELS.COMPLETED },
  { value: 'CANCELLED', label: REQUIREMENT_STATUS_LABELS.CANCELLED },
]

const status = ref<RequirementStatus | ''>('')
const page = ref(0)
const size = ref(10)
const loading = ref(true)
const items = ref<RequirementView[]>([])
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const res = await myRequirements({ status: status.value || undefined, page: page.value, size: size.value })
    items.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function switchTab(v: RequirementStatus | '') {
  status.value = v
  page.value = 0
  void load()
}

/* ---------- 投标抽屉：选标成交 ---------- */
const drawerVisible = ref(false)
const drawerReq = ref<RequirementView | null>(null)
const drawerProposals = ref<ProposalView[]>([])
const drawerLoading = ref(false)
const accepting = ref<number | null>(null)

async function openProposals(r: RequirementView) {
  drawerReq.value = r
  drawerVisible.value = true
  drawerLoading.value = true
  try {
    drawerProposals.value = await requirementProposals(r.id)
  } catch {
    drawerProposals.value = []
  } finally {
    drawerLoading.value = false
  }
}

async function onAccept(p: ProposalView) {
  try {
    await ElMessageBox.confirm(
      `确认与「${p.developer.nickname}」成交？成交价 ${formatPoints(p.price)}。成交后生成项目，需尽快完成托管付款。`,
      '选标成交',
      { type: 'warning', confirmButtonText: '确认成交', cancelButtonText: '再想想' },
    )
  } catch {
    return
  }
  accepting.value = p.id
  try {
    const res = await acceptProposal(p.id)
    ElMessage.success('已成交，项目已生成')
    drawerVisible.value = false
    router.push(`/projects/${res.project.id}`)
  } catch {
    /* ignore */
  } finally {
    accepting.value = null
  }
}

async function onReject(p: ProposalView) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt('填写落选原因（可选）', '婉退投标', { confirmButtonText: '确认婉退', cancelButtonText: '取消' })
    reason = (r.value || '').trim()
  } catch {
    return
  }
  try {
    await rejectProposal(p.id, reason || undefined)
    ElMessage.success('已婉退')
    if (drawerReq.value) void openProposals(drawerReq.value)
  } catch {
    /* ignore */
  }
}

async function contact(p: ProposalView) {
  if (!drawerReq.value) return
  try {
    const conv = await openConversation({ conversationType: 'REQUIREMENT', refId: drawerReq.value.id, peerId: p.developer.id })
    router.push(`/chat/${conv.id}`)
  } catch {
    /* ignore */
  }
}

async function onCancel(r: RequirementView) {
  let reason = ''
  try {
    const res = await ElMessageBox.prompt('说明取消原因（可选）', '取消需求', { type: 'warning', confirmButtonText: '确认取消', cancelButtonText: '返回' })
    reason = (res.value || '').trim()
  } catch {
    return
  }
  try {
    await cancelRequirement(r.id, reason || undefined)
    ElMessage.success('需求已取消')
    void load()
  } catch {
    /* ignore */
  }
}

onMounted(load)
</script>

<template>
  <div class="ig-page myreq">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">我的需求</h1>
        <p class="ig-page-head__sub">跟踪审核进度，查看投标并选标成交</p>
      </div>
      <el-button type="primary" round @click="router.push('/requirements/new')">
        <el-icon style="margin-right: 6px"><Plus /></el-icon>发布需求
      </el-button>
    </div>

    <el-tabs :model-value="status" class="myreq__tabs" @update:model-value="(v: any) => switchTab(v)">
      <el-tab-pane v-for="t in STATUS_TABS" :key="t.value" :label="t.label" :name="t.value" />
    </el-tabs>

    <div v-if="loading" class="myreq__list">
      <el-skeleton v-for="i in 4" :key="i" animated class="ig-card myreq__row myreq__row--skel">
        <template #template>
          <el-skeleton-item variant="h3" style="width: 40%" />
          <el-skeleton-item variant="text" style="margin-top: 12px; width: 70%" />
        </template>
      </el-skeleton>
    </div>

    <div v-else-if="items.length" class="myreq__list">
      <article v-for="r in items" :key="r.id" class="ig-card myreq__row">
        <div class="myreq__main">
          <div class="myreq__title-line" @click="router.push(`/requirements/${r.id}`)">
            <h3 class="myreq__title ig-ellipsis">{{ r.title }}</h3>
            <StatusTag :label="r.statusLabel" :type="requirementStatusTag(r.status)" size="small" dot />
          </div>
          <div class="myreq__meta">
            <span class="ig-money ig-money--accent">{{ formatPointBudget(r.budgetMin, r.budgetMax) }}</span>
            <span><el-icon><Tickets /></el-icon>{{ r.bidCount }} 投标</span>
            <span><el-icon><View /></el-icon>{{ r.viewCount }} 浏览</span>
            <TimeText :value="r.createdAt" />
          </div>
        </div>
        <div class="myreq__acts">
          <el-button
            v-if="r.status === 'OPEN'"
            type="primary"
            round
            size="small"
            :disabled="r.bidCount === 0"
            @click="openProposals(r)"
          >
            查看投标（{{ r.bidCount }}）
          </el-button>
          <el-button v-if="r.status === 'OPEN'" size="small" round @click="router.push(`/requirements/${r.id}/edit`)">编辑</el-button>
          <el-button
            v-if="r.status === 'OPEN' || r.status === 'PENDING_REVIEW'"
            size="small"
            round
            type="danger"
            plain
            @click="onCancel(r)"
          >取消</el-button>
          <el-button
            v-if="r.status === 'ASSIGNED'"
            size="small"
            round
            type="primary"
            plain
            @click="router.push('/projects?role=client')"
          >我的项目</el-button>
        </div>
      </article>
      <Pagination :page="page" :size="size" :total="total" @update:page="(v) => { page = v; load() }" />
    </div>

    <EmptyState v-else text="该状态下暂无需求" hint="发布一个需求，让开发者们卷起来" icon="Document">
      <template #action>
        <el-button type="primary" round @click="router.push('/requirements/new')">去发布</el-button>
      </template>
    </EmptyState>

    <!-- 投标抽屉 -->
    <el-drawer v-model="drawerVisible" :title="drawerReq ? `投标列表 · ${drawerReq.title}` : '投标列表'" size="520px">
      <div v-if="drawerLoading" style="padding: 8px">
        <el-skeleton animated :rows="6" />
      </div>
      <div v-else-if="drawerProposals.length" class="drawer__list">
        <article v-for="p in drawerProposals" :key="p.id" class="drawer__prop" :class="{ 'drawer__prop--accepted': p.status === 'ACCEPTED' }">
          <div class="drawer__prop-head">
            <UserCell :user="p.developer" size="small" />
            <StatusTag :label="p.statusLabel" :type="proposalStatusTag(p.status)" size="small" />
          </div>
          <div class="drawer__quote">
            <PointsText :value="p.price" accent size="lg" />
            <span>{{ p.deliveryDays }} 天交付</span>
          </div>
          <p class="drawer__letter ig-clamp-3">{{ p.coverLetter }}</p>
          <div v-if="p.status === 'SUBMITTED'" class="drawer__acts">
            <el-button type="primary" round size="small" :loading="accepting === p.id" @click="onAccept(p)">选标成交</el-button>
            <el-button round size="small" @click="onReject(p)">婉退</el-button>
            <el-button text type="primary" size="small" @click="contact(p)">
              <el-icon><ChatDotRound /></el-icon>沟通
            </el-button>
          </div>
        </article>
      </div>
      <EmptyState v-else text="暂无投标" hint="需求越清晰，投标来得越快" icon="Tickets" />
    </el-drawer>
  </div>
</template>

<style scoped>
.myreq__tabs { margin-bottom: var(--ig-sp-2); }
.myreq__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.myreq__row { display: flex; align-items: center; gap: var(--ig-sp-4); padding: var(--ig-sp-4); }
.myreq__row--skel { display: block; }
.myreq__main { flex: 1; min-width: 0; }
.myreq__title-line { display: flex; align-items: center; gap: var(--ig-sp-2); cursor: pointer; min-width: 0; }
.myreq__title { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); }
.myreq__title-line:hover .myreq__title { color: var(--ig-primary); }
.myreq__meta { display: flex; align-items: center; gap: var(--ig-sp-4); margin-top: var(--ig-sp-2); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); flex-wrap: wrap; }
.myreq__meta span { display: inline-flex; align-items: center; gap: 4px; }
.myreq__acts { display: flex; gap: var(--ig-sp-2); flex-wrap: wrap; justify-content: flex-end; }
.drawer__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.drawer__prop { border: 1px solid var(--ig-ink-100); border-radius: var(--ig-radius-lg); padding: var(--ig-sp-4); background: var(--ig-card-alt); }
.drawer__prop--accepted { border-color: var(--ig-jade-500); background: var(--ig-jade-50); }
.drawer__prop-head { display: flex; align-items: center; justify-content: space-between; }
.drawer__quote { display: flex; align-items: center; gap: var(--ig-sp-4); margin-top: var(--ig-sp-3); font-size: var(--ig-fs-sm); color: var(--ig-ink-500); }
.drawer__letter { margin: var(--ig-sp-2) 0 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); line-height: 1.65; }
.drawer__acts { display: flex; align-items: center; gap: var(--ig-sp-2); margin-top: var(--ig-sp-3); }
@media (max-width: 767.98px) {
  .myreq__row { flex-direction: column; align-items: stretch; }
  .myreq__acts { justify-content: flex-start; }
}
</style>
