<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cancelRequirement, getRequirement, requirementProposals,
} from '@/api/requirements'
import { acceptProposal, rejectProposal, withdrawProposal } from '@/api/proposals'
import { openConversation } from '@/api/chat'
import {
  proposalStatusTag, requirementStatusTag,
} from '@/utils/labels'
import { formatPointBudget, formatPoints, formatDateTime, num } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePointStore } from '@/stores/point'
import BidDialog from '@/components/common/BidDialog.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import PointsText from '@/components/common/PointsText.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'
import type { ProposalView, RequirementView } from '@/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const point = usePointStore()

const reqId = computed(() => Number(route.params.id))
const req = ref<RequirementView | null>(null)
const loading = ref(true)
const loadError = ref(false)
const proposals = ref<ProposalView[]>([])
const proposalsLoading = ref(false)
const bidVisible = ref(false)
const accepting = ref<number | null>(null)

/** 我的投标（当前登录开发者在该需求下的投标） */
const myProposal = computed(() =>
  proposals.value.find((p) => p.developer.id === auth.userId) ?? null,
)

/** 预算折算人民币参考（仅展示，不作为主单位） */
const budgetCnyHint = computed(() => {
  const r = req.value
  if (!r) return ''
  return `折算参考 ≈ ${point.cnyText(r.budgetMin)} – ${point.cnyText(r.budgetMax)}`
})

async function load() {
  loading.value = true
  loadError.value = false
  try {
    req.value = await getRequirement(reqId.value)
    if (req.value.canManage) void loadProposals()
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function loadProposals() {
  proposalsLoading.value = true
  try {
    proposals.value = await requirementProposals(reqId.value)
  } catch {
    /* 拦截器已提示 */
  } finally {
    proposalsLoading.value = false
  }
}

/** canManage 场景后端返回全部投标；对普通开发者仅能看到自己的（后端已裁剪），这里统一处理 */
const visibleProposals = computed(() => {
  if (req.value?.canManage) return proposals.value
  return myProposal.value ? [myProposal.value] : []
})

async function onAccept(p: ProposalView) {
  try {
    await ElMessageBox.confirm(
      `确认选择「${p.developer.nickname}」的投标成交？成交价 ${formatPoints(p.price)}，生成项目后需尽快完成托管付款。`,
      '选标成交',
      { type: 'warning', confirmButtonText: '确认成交', cancelButtonText: '再想想' },
    )
  } catch {
    return
  }
  accepting.value = p.id
  try {
    const res = await acceptProposal(p.id)
    ElMessage.success('已成交，项目已生成，请完成托管付款')
    router.push(`/projects/${res.project.id}`)
  } catch {
    /* 拦截器已提示 */
  } finally {
    accepting.value = null
  }
}

async function onReject(p: ProposalView) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt('填写落选原因（可选），将通知开发者', '婉退投标', {
      inputPlaceholder: '例如：预算超出预期',
      confirmButtonText: '确认婉退',
      cancelButtonText: '取消',
    })
    reason = (r.value || '').trim()
  } catch {
    return
  }
  try {
    await rejectProposal(p.id, reason || undefined)
    ElMessage.success('已婉退该投标')
    void loadProposals()
  } catch {
    /* ignore */
  }
}

async function onWithdraw(p: ProposalView) {
  try {
    await ElMessageBox.confirm('撤回后该需求如仍开放可再次投标，确认撤回投标？', '撤回投标', { type: 'warning' })
  } catch {
    return
  }
  try {
    await withdrawProposal(p.id)
    ElMessage.success('投标已撤回')
    void loadProposals()
  } catch {
    /* ignore */
  }
}

async function onCancelReq() {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt('说明取消原因（可选），将通知所有投标开发者', '取消需求', {
      inputPlaceholder: '例如：需求已线下解决',
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      type: 'warning',
    })
    reason = (r.value || '').trim()
  } catch {
    return
  }
  try {
    await cancelRequirement(reqId.value, reason || undefined)
    ElMessage.success('需求已取消')
    void load()
  } catch {
    /* ignore */
  }
}

async function contact(p: ProposalView) {
  try {
    const conv = await openConversation({ conversationType: 'REQUIREMENT', refId: reqId.value, peerId: p.developer.id })
    router.push(`/chat/${conv.id}`)
  } catch {
    /* ignore */
  }
}

async function contactClient() {
  if (!req.value) return
  try {
    const conv = await openConversation({ conversationType: 'REQUIREMENT', refId: req.value.id, peerId: req.value.client.id })
    router.push(`/messages/${conv.id}`)
  } catch {
    /* ignore */
  }
}

onMounted(load)
</script>

<template>
  <div class="ig-page detail">
    <el-skeleton v-if="loading" class="ig-card detail__skel" animated :rows="8" />

    <template v-else-if="req">
      <div class="detail__grid">
        <!-- 左：需求主体 -->
        <main class="detail__main">
          <div class="ig-card detail__head">
            <div class="detail__title-line">
              <h1 class="detail__title">{{ req.title }}</h1>
              <StatusTag :label="req.statusLabel" :type="requirementStatusTag(req.status)" size="large" dot />
            </div>
            <div class="detail__chips">
              <span class="ig-role-chip">{{ req.categoryLabel }}</span>
              <span v-for="t in req.skillTags" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
            </div>
            <div class="detail__facts">
              <div class="detail__fact">
                <span class="detail__fact-label">预算区间（资源点）</span>
                <span class="ig-money ig-money--accent detail__budget">{{ formatPointBudget(req.budgetMin, req.budgetMax) }}</span>
                <span class="detail__fact-cny">{{ budgetCnyHint }}</span>
              </div>
              <div class="detail__fact">
                <span class="detail__fact-label">期望工期</span>
                <b>{{ req.expectedDays ? req.expectedDays + ' 天' : '面议' }}</b>
              </div>
              <div class="detail__fact">
                <span class="detail__fact-label">截止日期</span>
                <b>{{ req.deadline ? formatDateTime(req.deadline).slice(0, 10) : '不限' }}</b>
              </div>
              <div class="detail__fact">
                <span class="detail__fact-label">发布时间</span>
                <b><TimeText :value="req.publishedAt || req.createdAt" /></b>
              </div>
            </div>
            <el-alert
              v-if="req.status === 'PENDING_REVIEW'"
              type="info" :closable="false" show-icon class="detail__alert"
              title="需求正在平台审核中，通过后将出现在需求大厅"
            />
            <el-alert
              v-if="req.status === 'REJECTED'"
              type="error" :closable="false" show-icon class="detail__alert"
              :title="`审核未通过${req.disputeReason ? '：' + req.disputeReason : ''}`"
            />
          </div>

          <div class="ig-card detail__desc">
            <h2 class="ig-section-title">需求描述</h2>
            <p class="detail__desc-text">{{ req.description }}</p>
          </div>

          <!-- 投标列表（发布者可见全部；投标者仅见自己） -->
          <section v-if="req.canManage || (auth.isDeveloper && req.status !== 'PENDING_REVIEW')" class="ig-card detail__props">
            <div class="ig-flex-between">
              <h2 class="ig-section-title" style="margin: 0">
                {{ req.canManage ? `投标列表（${proposals.length}）` : '我的投标' }}
              </h2>
              <el-button v-if="req.canManage" text type="primary" :loading="proposalsLoading" @click="loadProposals">
                <el-icon><Refresh /></el-icon>刷新
              </el-button>
            </div>

            <div v-if="proposalsLoading && req.canManage" style="margin-top: 16px">
              <el-skeleton animated :rows="4" />
            </div>

            <div v-else-if="visibleProposals.length" class="props__list">
              <article v-for="p in visibleProposals" :key="p.id" class="prop" :class="{ 'prop--accepted': p.status === 'ACCEPTED' }">
                <div class="prop__head">
                  <UserCell :user="p.developer" size="small" />
                  <div class="prop__status">
                    <StatusTag :label="p.statusLabel" :type="proposalStatusTag(p.status)" size="small" />
                    <span v-if="p.decidedAt" class="prop__decided">{{ formatDateTime(p.decidedAt) }}</span>
                  </div>
                </div>
                <div class="prop__quote">
                  <PointsText :value="p.price" accent size="lg" />
                  <span class="prop__days"><el-icon><Clock /></el-icon>{{ p.deliveryDays }} 天交付</span>
                  <a v-if="p.portfolioUrl" :href="p.portfolioUrl" target="_blank" rel="noopener" class="prop__link" @click.stop>
                    <el-icon><Link /></el-icon>作品链接
                  </a>
                </div>
                <p class="prop__letter">{{ p.coverLetter }}</p>
                <div class="prop__acts">
                  <template v-if="req.canManage && p.status === 'SUBMITTED'">
                    <el-button type="primary" round :loading="accepting === p.id" @click="onAccept(p)">选标成交</el-button>
                    <el-button round @click="onReject(p)">婉退</el-button>
                    <el-button text type="primary" @click="contact(p)">
                      <el-icon><ChatDotRound /></el-icon>联系 TA
                    </el-button>
                  </template>
                  <template v-else-if="!req.canManage && p.developer.id === auth.userId && p.status === 'SUBMITTED'">
                    <el-button round type="danger" plain @click="onWithdraw(p)">撤回投标</el-button>
                  </template>
                </div>
              </article>
            </div>

            <EmptyState
              v-else-if="req.canManage && req.status === 'OPEN'"
              text="还没有开发者投标"
              hint="可以在开发者市场邀请合适的人，或等待浏览转化"
              icon="Tickets"
            />
            <EmptyState v-else-if="!req.canManage" text="你还没有投标这个需求" icon="Tickets" />
          </section>
        </main>

        <!-- 右：操作与发起人 -->
        <aside class="detail__side">
          <div class="ig-card side__card">
            <p class="side__label">需求预算（资源点）</p>
            <p class="ig-money ig-money--accent side__money">{{ formatPointBudget(req.budgetMin, req.budgetMax) }}</p>
            <p class="side__cny">{{ budgetCnyHint }}</p>
            <p class="side__hint">结算时平台按费率收取服务费（约 10% 起，高等级有折扣）</p>

            <el-button
              v-if="req.canBid"
              type="primary"
              size="large"
              round
              class="side__cta"
              @click="bidVisible = true"
            >
              <el-icon style="margin-right: 6px"><Promotion /></el-icon>我要投标
            </el-button>
            <el-alert
              v-else-if="auth.isLoggedIn && auth.isDeveloper && !auth.isClient && req.status === 'OPEN'"
              type="warning" :closable="false" show-icon class="side__alert"
              title="当前无法投标：可能已投标或需求状态不允许"
            />

            <div v-if="req.canManage" class="side__ops">
              <el-button v-if="req.status === 'OPEN'" class="side__op" round @click="router.push(`/requirements/${req.id}/edit`)">编辑需求</el-button>
              <el-button
                v-if="req.status === 'OPEN' || req.status === 'PENDING_REVIEW'"
                class="side__op" type="danger" plain round @click="onCancelReq"
              >取消需求</el-button>
              <el-button
                v-if="req.acceptedProposalId"
                class="side__op" type="primary" plain round @click="router.push('/me/requirements')"
              >查看我的需求</el-button>
            </div>
          </div>

          <div class="ig-card side__card">
            <p class="side__label">发布者</p>
            <UserCell :user="req.client" size="large" />
            <div class="side__client-meta">
              <span><el-icon><Star /></el-icon>客户评分 {{ req.client.clientRatingAvg ? num(req.client.clientRatingAvg).toFixed(1) : '—' }}</span>
              <span><el-icon><Suitcase /></el-icon>完成 {{ req.client.completedProjects }} 单</span>
            </div>
            <el-button
              v-if="myProposal || req.canManage"
              class="side__contact"
              round
              plain
              @click="contactClient"
            >
              <el-icon style="margin-right: 4px"><ChatDotRound /></el-icon>发起会话
            </el-button>
          </div>

          <div class="ig-card side__card">
            <p class="side__label">互动数据</p>
            <div class="side__stats">
              <div><b>{{ req.bidCount }}</b><span>投标</span></div>
              <div><b>{{ req.viewCount }}</b><span>浏览</span></div>
            </div>
          </div>
        </aside>
      </div>

      <BidDialog v-model="bidVisible" :requirement="req" @submitted="load" />
    </template>

    <EmptyState v-else text="需求不存在或已删除" icon="Document">
      <template #action>
        <el-button round @click="router.push('/requirements')">返回需求大厅</el-button>
      </template>
    </EmptyState>
  </div>
</template>

<style scoped>
.detail__skel { padding: var(--ig-sp-5); border-radius: var(--ig-radius-lg); }
.detail__grid { display: grid; grid-template-columns: minmax(0, 1fr) 320px; gap: var(--ig-sp-4); align-items: start; }
.detail__main { display: flex; flex-direction: column; gap: var(--ig-sp-4); min-width: 0; }
.detail__head, .detail__desc, .detail__props, .side__card { padding: var(--ig-sp-5); }
.detail__title-line { display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.detail__title { margin: 0; font-size: var(--ig-fs-xl); font-weight: 800; color: var(--ig-ink-900); }
.detail__chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: var(--ig-sp-3); }
.detail__facts { display: grid; grid-template-columns: repeat(4, auto); gap: var(--ig-sp-3) var(--ig-sp-6); margin-top: var(--ig-sp-4); justify-content: start; }
.detail__fact { display: flex; flex-direction: column; gap: 2px; }
.detail__fact-label { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.detail__fact b { font-size: var(--ig-fs-sm); color: var(--ig-ink-800); }
.detail__budget { font-size: var(--ig-fs-md); }
.detail__fact-cny { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.detail__alert { margin-top: var(--ig-sp-4); }
.detail__desc-text { white-space: pre-wrap; line-height: 1.8; color: var(--ig-ink-700); margin: 0; }

.props__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); margin-top: var(--ig-sp-4); }
.prop { border: 1px solid var(--ig-ink-100); border-radius: var(--ig-radius-lg); padding: var(--ig-sp-4); background: var(--ig-card-alt); }
.prop--accepted { border-color: var(--ig-jade-500); background: var(--ig-jade-50); }
.prop__head { display: flex; align-items: center; justify-content: space-between; gap: var(--ig-sp-2); flex-wrap: wrap; }
.prop__status { display: flex; align-items: center; gap: var(--ig-sp-2); }
.prop__decided { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.prop__quote { display: flex; align-items: center; gap: var(--ig-sp-4); margin-top: var(--ig-sp-3); flex-wrap: wrap; }
.prop__days { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); }
.prop__link { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-sm); color: var(--ig-primary); text-decoration: none; }
.prop__letter { margin: var(--ig-sp-3) 0 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); line-height: 1.7; }
.prop__acts { display: flex; align-items: center; gap: var(--ig-sp-2); margin-top: var(--ig-sp-4); flex-wrap: wrap; }

.detail__side { display: flex; flex-direction: column; gap: var(--ig-sp-4); position: sticky; top: calc(var(--ig-header-h) + 16px); }
.side__label { margin: 0 0 6px; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); letter-spacing: 0.06em; }
.side__money { font-size: var(--ig-fs-xl); margin: 0; }
.side__cny { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); margin: 4px 0 0; }
.side__hint { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); line-height: 1.6; margin: var(--ig-sp-2) 0 var(--ig-sp-4); }
.side__cta { width: 100%; }
.side__alert { margin-top: var(--ig-sp-3); }
.side__ops { display: flex; flex-direction: column; gap: var(--ig-sp-2); margin-top: var(--ig-sp-4); }
.side__client-meta { display: flex; flex-direction: column; gap: 6px; margin-top: var(--ig-sp-3); font-size: var(--ig-fs-sm); color: var(--ig-ink-500); }
.side__client-meta span { display: inline-flex; align-items: center; gap: 5px; }
.side__contact { width: 100%; margin-top: var(--ig-sp-3); }
.side__stats { display: flex; gap: var(--ig-sp-6); }
.side__stats div { display: flex; flex-direction: column; }
.side__stats b { font-size: var(--ig-fs-lg); color: var(--ig-ink-900); }
.side__stats span { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }

@media (max-width: 1199.98px) {
  .detail__grid { grid-template-columns: 1fr; }
  .detail__side { position: static; flex-direction: row; flex-wrap: wrap; }
  .detail__side > * { flex: 1 1 260px; }
}
@media (max-width: 767.98px) {
  .detail__facts { grid-template-columns: repeat(2, auto); }
}
</style>
