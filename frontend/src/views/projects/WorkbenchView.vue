<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  acceptProject, cancelProject, createDispute, fundEscrow, getProject,
  requestRevision, submitDeliverable, updateProgress,
} from '@/api/projects'
import { openConversation } from '@/api/chat'
import { formatDateTime, formatPercent, formatPoints, avatarText } from '@/utils/format'
import { projectStatusTag, deliverableStatusTag } from '@/utils/labels'
import { useAuthStore } from '@/stores/auth'
import { usePointStore } from '@/stores/point'
import ChatPanel from '@/components/common/ChatPanel.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import FileUpload from '@/components/common/FileUpload.vue'
import ScoreStars from '@/components/common/ScoreStars.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'
import type { ProjectView } from '@/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const point = usePointStore()

const projectId = computed(() => Number(route.params.id))
const p = ref<ProjectView | null>(null)
const loading = ref(true)
const notFound = ref(false)
const busy = ref<string | null>(null)

async function load() {
  loading.value = true
  notFound.value = false
  try {
    p.value = await getProject(projectId.value)
    if (!conversationId.value) void initChat()
  } catch {
    notFound.value = true
  } finally {
    loading.value = false
  }
}

/* ---------- 内嵌聊天 ---------- */
const conversationId = ref<number | null>(null)
const chatReady = ref(false)

async function initChat() {
  if (!p.value) return
  const me = auth.userId
  const peer = p.value.client.id === me ? p.value.developer : p.value.client
  try {
    const conv = await openConversation({ conversationType: 'PROJECT', refId: p.value.id, peerId: peer.id })
    conversationId.value = conv.id
  } catch {
    /* 非项目成员等情况：不展示聊天 */
  } finally {
    chatReady.value = true
  }
}

/* ---------- 对话框状态 ---------- */
const dlg = reactive({
  progress: false,
  deliver: false,
  accept: false,
  revision: false,
  cancel: false,
  dispute: false,
})
type DlgForm = { note: string; reason: string; progress: number; fileUrls: string[]; claimAmount: number | undefined }
const forms = reactive<Record<string, DlgForm>>({
  progress: { note: '', reason: '', progress: 50, fileUrls: [], claimAmount: undefined },
  deliver: { note: '', reason: '', progress: 0, fileUrls: [], claimAmount: undefined },
  accept: { note: '', reason: '', progress: 0, fileUrls: [], claimAmount: undefined },
  revision: { note: '', reason: '', progress: 0, fileUrls: [], claimAmount: undefined },
  cancel: { note: '', reason: '', progress: 0, fileUrls: [], claimAmount: undefined },
  dispute: { note: '', reason: '', progress: 0, fileUrls: [], claimAmount: undefined },
})

function openDlg(k: keyof typeof dlg) {
  Object.keys(forms).forEach((key) => {
    forms[key] = { note: '', reason: '', progress: key === 'progress' ? (p.value?.progress ?? 0) + 10 : 0, fileUrls: [], claimAmount: undefined }
  })
  dlg[k] = true
}

async function run(key: keyof typeof dlg, fn: () => Promise<ProjectView | unknown>, okMsg: string) {
  busy.value = key
  try {
    await fn()
    ElMessage.success(okMsg)
    dlg[key] = false
    await load()
  } catch {
    /* 拦截器已提示（状态机冲突 5001/409 亦在此） */
  } finally {
    busy.value = null
  }
}

/* ---------- 各动作（严格以 actions.* 控制显隐） ---------- */
async function onFund() {
  if (!p.value) return
  try {
    await ElMessageBox.confirm(
      `将托管 ${formatPoints(p.value.escrowAmount)}（成交价全额，折算参考 ${point.cnyText(p.value.escrowAmount)}）至平台，确认付款？托管后点数冻结、开发者开始交付，验收通过才会结算。`,
      '托管付款',
      { type: 'warning', confirmButtonText: '确认托管付款', cancelButtonText: '再想想' },
    )
  } catch {
    return
  }
  busy.value = 'fund'
  try {
    await fundEscrow(p.value.id)
    ElMessage.success('托管付款成功，项目已开工')
    await load()
  } catch {
    /* ignore */
  } finally {
    busy.value = null
  }
}

const DISPUTE_REASONS = ['开发者失联或长时间不交付', '交付质量与需求严重不符', '客户拒绝无理验收', '需求范围重大变更未达成一致', '其他'] as const

function goReview(direction: 'client' | 'developer') {
  router.push(`/projects/${projectId.value}/review`)
}

onMounted(load)
</script>

<template>
  <div class="ig-page wb">
    <el-skeleton v-if="loading" class="ig-card wb__skel" animated :rows="10" />

    <template v-else-if="p">
      <!-- 页头 -->
      <div class="wb__head ig-card">
        <div class="wb__head-main">
          <div class="wb__title-line">
            <span class="wb__no">{{ p.projectNo }}</span>
            <StatusTag :label="p.statusLabel" :type="projectStatusTag(p.status)" size="large" dot />
          </div>
          <h1 class="wb__title">{{ p.title }}</h1>
          <div class="wb__people">
            <div class="wb__person">
              <span class="wb__person-tag">需求方</span>
              <UserCell :user="p.client" size="small" />
            </div>
            <el-icon class="wb__people-arrow"><Right /></el-icon>
            <div class="wb__person">
              <span class="wb__person-tag">开发者</span>
              <UserCell :user="p.developer" size="small" />
            </div>
          </div>
        </div>
        <div class="wb__head-money">
          <div class="wb__money-main">
            <span class="wb__money-label">成交价（资源点）</span>
            <b class="ig-money wb__price">{{ formatPoints(p.agreedPrice) }}</b>
            <p class="wb__price-cny">折算参考 ≈ {{ point.cnyText(p.agreedPrice) }}</p>
          </div>
          <div class="wb__money-sub">
            服务费 {{ formatPercent(p.feeRate) }}（{{ formatPoints(p.platformFee) }}） · 开发者到手
            <b class="ig-money ig-money--in">{{ formatPoints(p.developerIncome) }}</b>
          </div>
        </div>
      </div>

      <div class="wb__grid">
        <main class="wb__main">
          <!-- 操作区：仅由 actions.* 决定 -->
          <div v-if="p.actions" class="wb__actions ig-card">
            <span class="wb__actions-label">可执行操作</span>
            <div class="wb__actions-btns">
              <el-button v-if="p.actions.canFund" type="primary" round @click="onFund" :loading="busy === 'fund'">
                <el-icon style="margin-right: 4px"><Lock /></el-icon>托管付款
              </el-button>
              <el-button v-if="p.actions.canUpdateProgress" round type="primary" plain @click="openDlg('progress')">
                <el-icon style="margin-right: 4px"><TrendCharts /></el-icon>更新进度
              </el-button>
              <el-button v-if="p.actions.canDeliver" round type="primary" @click="openDlg('deliver')">
                <el-icon style="margin-right: 4px"><Upload /></el-icon>提交交付物
              </el-button>
              <el-button v-if="p.actions.canAccept" round type="success" @click="openDlg('accept')">
                <el-icon style="margin-right: 4px"><CircleCheck /></el-icon>验收并结算
              </el-button>
              <el-button v-if="p.actions.canRequestRevision" round @click="openDlg('revision')">
                <el-icon style="margin-right: 4px"><RefreshLeft /></el-icon>要求修改
              </el-button>
              <el-button v-if="p.actions.canCancel" round type="danger" plain @click="openDlg('cancel')">
                <el-icon style="margin-right: 4px"><CircleClose /></el-icon>取消项目
              </el-button>
              <el-button v-if="p.actions.canDispute" round type="danger" @click="openDlg('dispute')">
                <el-icon style="margin-right: 4px"><Flag /></el-icon>发起纠纷
              </el-button>
              <el-button v-if="p.actions.canReviewDeveloper" round type="warning" plain @click="goReview('developer')">
                <el-icon style="margin-right: 4px"><Star /></el-icon>评价开发者
              </el-button>
              <el-button v-if="p.actions.canReviewClient" round type="warning" plain @click="goReview('client')">
                <el-icon style="margin-right: 4px"><Star /></el-icon>评价客户
              </el-button>
              <span
                v-if="!Object.values(p.actions).some(Boolean)"
                class="wb__actions-empty"
              >当前状态暂无可执行操作，可先与对方在下方沟通</span>
            </div>
          </div>

          <!-- 进度与关键时间 -->
          <section class="ig-card wb__section">
            <h2 class="ig-section-title">交付进度</h2>
            <el-progress
              v-if="p.status === 'IN_PROGRESS' || p.status === 'REVISION' || p.status === 'DELIVERED'"
              :percentage="p.progress"
              :stroke-width="12"
              striped
              class="wb__progress"
            />
            <p v-if="p.milestoneNote" class="wb__milestone"><el-icon><Promotion /></el-icon>最近里程碑：{{ p.milestoneNote }}</p>
            <div class="wb__times">
              <div><i>创建</i><TimeText :value="p.createdAt" /></div>
              <div v-if="p.fundedAt"><i>托管</i><TimeText :value="p.fundedAt" /></div>
              <div v-if="p.startedAt"><i>开工</i><TimeText :value="p.startedAt" /></div>
              <div v-if="p.deliveredAt"><i>交付</i><TimeText :value="p.deliveredAt" /></div>
              <div v-if="p.completedAt"><i>完成</i><TimeText :value="p.completedAt" /></div>
              <div v-if="p.cancelledAt"><i>取消</i><TimeText :value="p.cancelledAt" /></div>
            </div>
            <el-alert v-if="p.closeReason" type="info" :closable="false" show-icon class="wb__close-reason" :title="`关闭原因：${p.closeReason}`" />
          </section>

          <!-- 交付物 -->
          <section class="ig-card wb__section">
            <div class="ig-flex-between">
              <h2 class="ig-section-title" style="margin: 0">交付物（共 {{ p.deliverables.length }} 轮）</h2>
            </div>
            <div v-if="p.deliverables.length" class="dlv__list">
              <article v-for="d in p.deliverables" :key="d.id" class="dlv">
                <div class="dlv__head">
                  <span class="dlv__round">第 {{ d.round }} 轮</span>
                  <StatusTag :label="d.statusLabel" :type="deliverableStatusTag(d.status)" size="small" />
                  <span class="dlv__by">{{ d.submittedBy }} · <TimeText :value="d.submittedAt" /></span>
                </div>
                <p class="dlv__note">{{ d.note }}</p>
                <div v-if="d.fileUrls.length" class="dlv__files">
                  <a v-for="(f, i) in d.fileUrls" :key="i" :href="f" target="_blank" rel="noopener" class="dlv__file">
                    <el-icon><Document /></el-icon>{{ decodeURIComponent(f.split('/').pop() || `文件${i + 1}`) }}
                  </a>
                </div>
                <p v-if="d.reviewNote" class="dlv__review">
                  <el-icon><Comment /></el-icon>审阅意见：{{ d.reviewNote }}
                  <span v-if="d.reviewedAt" class="dlv__review-time">（{{ formatDateTime(d.reviewedAt) }}）</span>
                </p>
              </article>
            </div>
            <EmptyState v-else text="还没有提交交付物" hint="开发者完成阶段交付后可在此提交" icon="Document" />
          </section>

          <!-- 时间轴 -->
          <section class="ig-card wb__section">
            <h2 class="ig-section-title">项目时间轴</h2>
            <el-timeline v-if="p.timeline.length" class="wb__timeline">
              <el-timeline-item
                v-for="(t, i) in p.timeline"
                :key="i"
                :timestamp="formatDateTime(t.time)"
                :type="i === p.timeline.length - 1 ? 'primary' : ''"
                :hollow="i !== p.timeline.length - 1"
                placement="top"
              >
                <b class="tl__title">{{ t.title }}</b>
                <p class="tl__desc">{{ t.description }}</p>
              </el-timeline-item>
            </el-timeline>
            <EmptyState v-else text="暂无时间轴记录" icon="Clock" />
          </section>

          <!-- 双向评价结果 -->
          <section v-if="p.reviewClient || p.reviewDeveloper" class="ig-card wb__section">
            <h2 class="ig-section-title">协作互评</h2>
            <div class="rvw__grid">
              <div v-if="p.reviewDeveloper" class="rvw">
                <p class="rvw__dir">{{ p.reviewDeveloper.directionLabel }}</p>
                <ScoreStars :value="p.reviewDeveloper.score" />
                <div v-if="p.reviewDeveloper.tags.length" class="rvw__tags">
                  <span v-for="t in p.reviewDeveloper.tags" :key="t" class="ig-role-chip">{{ t }}</span>
                </div>
                <p v-if="p.reviewDeveloper.comment" class="rvw__comment">{{ p.reviewDeveloper.comment }}</p>
              </div>
              <div v-if="p.reviewClient" class="rvw">
                <p class="rvw__dir">{{ p.reviewClient.directionLabel }}</p>
                <ScoreStars :value="p.reviewClient.score" />
                <div v-if="p.reviewClient.tags.length" class="rvw__tags">
                  <span v-for="t in p.reviewClient.tags" :key="t" class="ig-role-chip">{{ t }}</span>
                </div>
                <p v-if="p.reviewClient.comment" class="rvw__comment">{{ p.reviewClient.comment }}</p>
              </div>
            </div>
          </section>
        </main>

        <aside class="wb__side">
          <!-- 资金卡 -->
          <div class="ig-card wb__money-card">
            <p class="wb__card-title">资源点托管</p>
            <div class="wb__fund-row"><span>托管金额（点）</span><b class="ig-money">{{ formatPoints(p.escrowAmount) }}</b></div>
            <div class="wb__fund-row"><span>平台服务费（{{ formatPercent(p.feeRate) }}）</span><b class="ig-money ig-money--out">{{ formatPoints(p.platformFee) }}</b></div>
            <div class="wb__fund-row"><span>开发者到手（点）</span><b class="ig-money ig-money--in">{{ formatPoints(p.developerIncome) }}</b></div>
            <p class="wb__fund-cny">按 1 元 = {{ point.rate }} {{ point.unitLabel }} 折算，托管金额约合 {{ point.cnyText(p.escrowAmount) }}</p>
            <el-alert
              v-if="p.status === 'PENDING_FUNDING'"
              type="warning" :closable="false" show-icon class="wb__fund-alert"
              title="等待客户托管付款后开工"
            />
            <el-alert
              v-else-if="p.fundedAt && p.status !== 'COMPLETED' && p.status !== 'CANCELLED'"
              type="success" :closable="false" show-icon class="wb__fund-alert"
              title="资金已由平台托管，验收通过后自动结算"
            />
          </div>

          <!-- 聊天 -->
          <div v-if="conversationId" class="ig-card wb__chat">
            <p class="wb__card-title"><el-icon><ChatDotRound /></el-icon>项目沟通</p>
            <ChatPanel :conversation-id="conversationId" :peer-name="p.client.id === auth.userId ? p.developer.nickname : p.client.nickname" />
          </div>
          <div v-else-if="chatReady" class="ig-card wb__chat wb__chat--off">
            <p class="wb__card-title"><el-icon><ChatDotRound /></el-icon>项目沟通</p>
            <p class="wb__chat-off-hint">当前账号不是项目成员，无法查看会话</p>
          </div>

          <div class="ig-card wb__req-link">
            <el-button text type="primary" @click="router.push(`/requirements/${p.requirementId}`)">
              <el-icon><Document /></el-icon>查看原始需求
            </el-button>
            <el-button text type="primary" @click="router.push('/projects')">
              <el-icon><Grid /></el-icon>返回我的项目
            </el-button>
          </div>
        </aside>
      </div>

      <!-- ============ 对话框 ============ -->
      <el-dialog v-model="dlg.progress" title="更新交付进度" width="440px">
        <el-form label-position="top">
          <el-form-item label="当前进度（%）">
            <el-slider v-model="forms.progress.progress" :min="0" :max="100" :step="5" show-input />
          </el-form-item>
          <el-form-item label="里程碑说明">
            <el-input v-model="forms.progress.note" type="textarea" :rows="3" maxlength="300" show-word-limit placeholder="例如：完成首页与登录模块，进入接口联调" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dlg.progress = false">取消</el-button>
          <el-button type="primary" :loading="busy === 'progress'" @click="run('progress', () => updateProgress(p!.id, { progress: forms.progress.progress, note: forms.progress.note || undefined }), '进度已更新')">提交更新</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="dlg.deliver" title="提交交付物" width="520px">
        <el-form label-position="top">
          <el-form-item label="交付说明" required>
            <el-input v-model="forms.deliver.note" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="说明本次交付范围、部署方式、验收指引" />
          </el-form-item>
          <el-form-item label="交付文件">
            <FileUpload v-model="forms.deliver.fileUrls" tip="源代码包 / 部署包 / 文档等，单个不超过 10MB" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dlg.deliver = false">取消</el-button>
          <el-button type="primary" :loading="busy === 'deliver'" :disabled="!forms.deliver.note.trim()" @click="run('deliver', () => submitDeliverable(p!.id, { note: forms.deliver.note.trim(), fileUrls: forms.deliver.fileUrls }), '交付物已提交，等待客户验收')">提交交付</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="dlg.accept" title="验收并结算" width="440px">
        <el-alert type="success" :closable="false" show-icon class="dlg__alert" :title="`确认验收通过？托管的 ${formatPoints(p.escrowAmount)} 将结算给开发者（平台收取 ${formatPoints(p.platformFee)} 服务费），双方可互评。`" />
        <el-form label-position="top">
          <el-form-item label="验收备注（可选）">
            <el-input v-model="forms.accept.note" type="textarea" :rows="2" maxlength="200" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dlg.accept = false">再检查一下</el-button>
          <el-button type="primary" :loading="busy === 'accept'" @click="run('accept', () => acceptProject(p!.id, forms.accept.note || undefined), '验收完成，资金已结算')">确认验收结算</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="dlg.revision" title="要求修改" width="440px">
        <el-form label-position="top">
          <el-form-item label="修改意见" required>
            <el-input v-model="forms.revision.note" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="逐条列出需要修改的点，越具体越好" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dlg.revision = false">取消</el-button>
          <el-button type="primary" :loading="busy === 'revision'" :disabled="!forms.revision.note.trim()" @click="run('revision', () => requestRevision(p!.id, forms.revision.note.trim()), '已打回，等待开发者修改后再次交付')">打回修改</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="dlg.cancel" title="取消项目" width="440px">
        <el-form label-position="top">
          <el-form-item label="取消原因" required>
            <el-input v-model="forms.cancel.reason" type="textarea" :rows="3" maxlength="300" show-word-limit placeholder="将记录在项目时间轴并通知对方" />
          </el-form-item>
        </el-form>
        <el-alert v-if="p.fundedAt" type="warning" :closable="false" show-icon class="dlg__alert" title="已托管的资源点将按平台规则退回，具体以流水为准" />
        <template #footer>
          <el-button @click="dlg.cancel = false">返回</el-button>
          <el-button type="danger" :loading="busy === 'cancel'" :disabled="!forms.cancel.reason.trim()" @click="run('cancel', () => cancelProject(p!.id, forms.cancel.reason.trim()), '项目已取消')">确认取消</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="dlg.dispute" title="发起纠纷仲裁" width="480px">
        <el-alert type="error" :closable="false" show-icon class="dlg__alert" title="纠纷将由平台管理员介入仲裁分账，请提供充分依据" />
        <el-form label-position="top">
          <el-form-item label="纠纷原因" required>
            <el-select v-model="forms.dispute.note" placeholder="选择或补充" style="width: 100%" filterable allow-create>
              <el-option v-for="r in DISPUTE_REASONS" :key="r" :label="r" :value="r" />
            </el-select>
          </el-form-item>
          <el-form-item label="详细说明">
            <el-input v-model="forms.dispute.reason" type="textarea" :rows="4" maxlength="800" show-word-limit placeholder="事情经过、双方沟通结论、你的诉求依据" />
          </el-form-item>
          <el-form-item label="诉求金额（资源点，可选）">
            <el-input-number v-model="forms.dispute.claimAmount" :min="0" :step="100" :precision="0" style="width: 100%" placeholder="希望退款或放款的点数" />
            <p v-if="(forms.dispute.claimAmount ?? 0) > 0" class="wb__cny-hint">折算参考 ≈ {{ point.cnyText(forms.dispute.claimAmount) }}</p>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dlg.dispute = false">取消</el-button>
          <el-button type="danger" :loading="busy === 'dispute'" :disabled="!forms.dispute.note" @click="run('dispute', () => createDispute(p!.id, { reason: forms.dispute.note, detail: forms.dispute.reason || undefined, claimAmount: forms.dispute.claimAmount ?? null }), '纠纷已提交，等待平台仲裁')">提交仲裁</el-button>
        </template>
      </el-dialog>
    </template>

    <EmptyState v-else text="项目不存在或你无权查看" icon="Briefcase">
      <template #action>
        <el-button round @click="router.push('/projects')">返回我的项目</el-button>
      </template>
    </EmptyState>
  </div>
</template>

<style scoped>
.wb__skel { padding: var(--ig-sp-5); }
.wb__head { display: flex; justify-content: space-between; gap: var(--ig-sp-5); padding: var(--ig-sp-5); margin-bottom: var(--ig-sp-4); flex-wrap: wrap; }
.wb__head-main { min-width: 0; flex: 1; }
.wb__title-line { display: flex; align-items: center; gap: var(--ig-sp-3); }
.wb__no { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); font-family: ui-monospace, monospace; }
.wb__title { margin: var(--ig-sp-2) 0 var(--ig-sp-3); font-size: var(--ig-fs-xl); font-weight: 800; color: var(--ig-ink-900); }
.wb__people { display: flex; align-items: center; gap: var(--ig-sp-4); flex-wrap: wrap; }
.wb__person { display: flex; align-items: center; gap: var(--ig-sp-2); }
.wb__person-tag { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); background: var(--ig-card-alt); padding: 2px 8px; border-radius: var(--ig-radius-pill); }
.wb__people-arrow { color: var(--ig-ink-300); }
.wb__head-money { text-align: right; }
.wb__money-label { display: block; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.wb__price { font-size: var(--ig-fs-2xl, 24px); font-weight: 800; }
.wb__price-cny { margin: 2px 0 0; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.wb__money-sub { font-size: var(--ig-fs-xs); color: var(--ig-ink-500); margin-top: 6px; }

.wb__grid { display: grid; grid-template-columns: minmax(0, 1fr) 340px; gap: var(--ig-sp-4); align-items: start; }
.wb__main { display: flex; flex-direction: column; gap: var(--ig-sp-4); min-width: 0; }
.wb__actions { padding: var(--ig-sp-4) var(--ig-sp-5); display: flex; align-items: center; gap: var(--ig-sp-4); flex-wrap: wrap; }
.wb__actions-label { font-size: var(--ig-fs-sm); font-weight: 700; color: var(--ig-ink-700); flex-shrink: 0; }
.wb__actions-btns { display: flex; gap: var(--ig-sp-2); flex-wrap: wrap; }
.wb__actions-empty { font-size: var(--ig-fs-sm); color: var(--ig-ink-400); }

.wb__section { padding: var(--ig-sp-5); }
.wb__progress { margin-bottom: var(--ig-sp-3); }
.wb__milestone { display: flex; align-items: center; gap: 6px; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); margin: 0 0 var(--ig-sp-3); }
.wb__times { display: flex; gap: var(--ig-sp-5); flex-wrap: wrap; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.wb__times div { display: flex; align-items: center; gap: 6px; }
.wb__times i { font-style: normal; color: var(--ig-ink-400); }
.wb__close-reason { margin-top: var(--ig-sp-3); }

.dlv__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); margin-top: var(--ig-sp-4); }
.dlv { border: 1px solid var(--ig-ink-100); border-radius: var(--ig-radius-lg); padding: var(--ig-sp-4); background: var(--ig-card-alt); }
.dlv__head { display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.dlv__round { font-weight: 700; color: var(--ig-jade-600); font-size: var(--ig-fs-sm); }
.dlv__by { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); margin-left: auto; }
.dlv__note { margin: var(--ig-sp-2) 0 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); line-height: 1.7; }
.dlv__files { display: flex; flex-wrap: wrap; gap: var(--ig-sp-2); margin-top: var(--ig-sp-3); }
.dlv__file { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-xs); color: var(--ig-primary); background: var(--ig-card); border: 1px solid var(--ig-ink-100); padding: 4px 10px; border-radius: var(--ig-radius-pill); text-decoration: none; max-width: 240px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.dlv__file:hover { border-color: var(--ig-primary); }
.dlv__review { display: flex; align-items: flex-start; gap: 6px; margin: var(--ig-sp-3) 0 0; font-size: var(--ig-fs-xs); color: var(--ig-accent-deep); background: rgba(217, 142, 43, 0.08); padding: 8px 10px; border-radius: var(--ig-radius-sm); }
.dlv__review-time { color: var(--ig-ink-400); }

.wb__timeline { margin-top: var(--ig-sp-3); }
.tl__title { font-size: var(--ig-fs-sm); color: var(--ig-ink-800); }
.tl__desc { margin: 2px 0 0; font-size: var(--ig-fs-xs); color: var(--ig-ink-500); line-height: 1.6; }

.rvw__grid { display: grid; grid-template-columns: 1fr 1fr; gap: var(--ig-sp-4); margin-top: var(--ig-sp-3); }
.rvw { border: 1px solid var(--ig-ink-100); border-radius: var(--ig-radius-lg); padding: var(--ig-sp-4); }
.rvw__dir { margin: 0 0 6px; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.rvw__tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: var(--ig-sp-2); }
.rvw__comment { margin: var(--ig-sp-2) 0 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); }

.wb__side { display: flex; flex-direction: column; gap: var(--ig-sp-4); position: sticky; top: calc(var(--ig-header-h) + 16px); }
.wb__money-card, .wb__chat, .wb__req-link { padding: var(--ig-sp-4); }
.wb__card-title { margin: 0 0 var(--ig-sp-3); font-weight: 700; font-size: var(--ig-fs-sm); color: var(--ig-ink-800); display: flex; align-items: center; gap: 6px; }
.wb__fund-row { display: flex; justify-content: space-between; align-items: center; padding: 5px 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); }
.wb__fund-row b { color: var(--ig-ink-800); }
.wb__fund-cny { margin: var(--ig-sp-2) 0 0; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.wb__fund-alert { margin-top: var(--ig-sp-3); }
.wb__cny-hint { margin: 6px 0 0; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.wb__chat { display: flex; flex-direction: column; }
.wb__chat--off { align-items: flex-start; }
.wb__chat-off-hint { font-size: var(--ig-fs-sm); color: var(--ig-ink-400); margin: 0; }
.wb__req-link { display: flex; flex-direction: column; align-items: flex-start; }

.dlg__alert { margin-bottom: var(--ig-sp-4); }

@media (max-width: 1199.98px) {
  .wb__grid { grid-template-columns: 1fr; }
  .wb__side { position: static; flex-direction: row; flex-wrap: wrap; }
  .wb__side > * { flex: 1 1 300px; }
  .rvw__grid { grid-template-columns: 1fr; }
}
@media (max-width: 767.98px) {
  .wb__head { flex-direction: column; }
  .wb__head-money { text-align: left; }
}
</style>
