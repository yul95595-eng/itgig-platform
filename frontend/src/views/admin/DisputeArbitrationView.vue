<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Check, Refresh, Search, View } from '@element-plus/icons-vue'
import { getDispute, listDisputes, resolveDispute } from '@/api/admin'
import { getProject } from '@/api/projects'
import type { DisputeResolution, DisputeStatus, DisputeView, PageResult } from '@/types'
import {
  DISPUTE_RESOLUTION_LABELS, DISPUTE_STATUS_LABELS,
  DISPUTE_RESOLUTION_OPTIONS, disputeStatusTag, optionsOf,
} from '@/utils/labels'
import { formatPoints } from '@/utils/format'
import { usePointStore } from '@/stores/point'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'

const router = useRouter()
const point = usePointStore()
const loading = ref(true)
const rows = ref<DisputeView[]>([])
const total = ref(0)
const query = reactive({
  status: 'OPEN' as DisputeStatus | '',
  page: 0,
  size: 10,
})

/* ---------- 抽屉状态 ---------- */
const drawerOpen = ref(false)
const detailLoading = ref(false)
const current = ref<DisputeView | null>(null)
const escrow = ref<number | null>(null)
const submitting = ref(false)

const form = reactive({
  resolution: 'REFUND_FULL' as DisputeResolution,
  refundAmount: null as number | null,
  releaseAmount: null as number | null,
  note: '',
})

const isPartial = computed(
  () => form.resolution === 'REFUND_PARTIAL' || form.resolution === 'RELEASE_PARTIAL',
)

const sumAmount = computed(() => (form.refundAmount ?? 0) + (form.releaseAmount ?? 0))
const remainFee = computed(() =>
  escrow.value === null ? null : Math.max(0, escrow.value - sumAmount.value),
)

async function load() {
  loading.value = true
  try {
    const res: PageResult<DisputeView> = await listDisputes({
      status: query.status || undefined,
      page: query.page,
      size: query.size,
    })
    rows.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 0
  load()
}

async function openDrawer(row: DisputeView) {
  drawerOpen.value = true
  detailLoading.value = true
  current.value = null
  escrow.value = null
  form.resolution = 'REFUND_FULL'
  form.refundAmount = null
  form.releaseAmount = null
  form.note = ''
  try {
    const d = await getDispute(row.id)
    current.value = d
    /* DisputeView 无托管额字段，经项目详情获取 escrowAmount */
    const p = await getProject(d.projectId)
    escrow.value = p.escrowAmount
  } catch {
    /* 拦截器已提示 */
  } finally {
    detailLoading.value = false
  }
}

async function submit() {
  const d = current.value
  if (!d) return
  if (isPartial.value) {
    const refund = form.refundAmount ?? 0
    const release = form.releaseAmount ?? 0
    if (refund <= 0 && release <= 0) {
      ElMessage.warning('部分裁决时，退款与放款点数至少填写一项且大于 0')
      return
    }
    if (escrow.value !== null && refund + release > escrow.value) {
      ElMessage.warning(`退款与放款合计不能超过托管点数 ${formatPoints(escrow.value)}`)
      return
    }
  }
  if (form.note.length > 500) {
    ElMessage.warning('裁决备注不能超过 500 字')
    return
  }
  submitting.value = true
  try {
    await resolveDispute(d.id, {
      resolution: form.resolution,
      refundAmount: isPartial.value ? form.refundAmount ?? 0 : null,
      releaseAmount: isPartial.value ? form.releaseAmount ?? 0 : null,
      note: form.note.trim() || undefined,
    })
    ElMessage.success('仲裁裁决已生效，托管资源点已按分账规则处理')
    drawerOpen.value = false
    load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

function fillHalf() {
  if (escrow.value === null) return
  form.refundAmount = Math.floor(escrow.value / 2)
  form.releaseAmount = escrow.value - form.refundAmount
}

function fillRefundOnly() {
  form.refundAmount = escrow.value ?? null
  form.releaseAmount = 0
}

function fillReleaseOnly() {
  form.refundAmount = 0
  form.releaseAmount = escrow.value ?? null
}

onMounted(load)
</script>

<template>
  <section class="dis">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">纠纷仲裁</h1>
        <p class="ig-page-head__sub">对进入纠纷状态的项目进行托管资源点分账裁决</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div class="ig-card dis__toolbar">
      <el-select v-model="query.status" placeholder="全部状态" clearable class="dis__sel" @change="search">
        <el-option v-for="o in optionsOf(DISPUTE_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <div class="ig-grow" />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
    </div>

    <div class="ig-card dis__table">
      <ListSkeleton v-if="loading" variant="table" :rows="5" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="项目" min-width="150">
          <template #default="{ row }">
            <div class="proj">
              <span class="mono">{{ row.projectNo }}</span>
              <el-button link type="primary" class="proj__link" @click="router.push(`/projects/${row.projectId}`)">
                进入工作台
              </el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="发起方" width="110" show-overflow-tooltip>
          <template #default="{ row }">{{ row.initiatorName }}</template>
        </el-table-column>
        <el-table-column label="应诉方" width="110" show-overflow-tooltip>
          <template #default="{ row }">{{ row.respondentName }}</template>
        </el-table-column>
        <el-table-column label="纠纷原因" min-width="200">
          <template #default="{ row }">
            <p class="ig-clamp-2 reason">{{ row.reason }}</p>
          </template>
        </el-table-column>
        <el-table-column label="主张金额（点）" width="130" align="right">
          <template #default="{ row }">{{ row.claimAmount === null ? '—' : formatPoints(row.claimAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="row.statusLabel || DISPUTE_STATUS_LABELS[row.status as DisputeStatus]" :type="disputeStatusTag(row.status)" dot />
          </template>
        </el-table-column>
        <el-table-column label="发起时间" width="112">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'OPEN'"
              link
              type="danger"
              @click="openDrawer(row)"
            >
              裁决
            </el-button>
            <el-button v-else link type="primary" :icon="View" @click="openDrawer(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的纠纷"
        hint="默认展示「仲裁中」队列；项目开发者和客户在工作台发起纠纷后会进入此处。"
        icon="Flag"
      />

      <Pagination
        v-if="total > 0"
        :page="query.page"
        :size="query.size"
        :total="total"
        @update:page="(v: number) => { query.page = v; load() }"
      />
    </div>

    <!-- 详情 / 裁决抽屉 -->
    <el-drawer v-model="drawerOpen" size="560px" :title="current && current.status === 'OPEN' ? '纠纷裁决' : '纠纷详情'">
      <template #default>
        <ListSkeleton v-if="detailLoading" :rows="5" />

        <template v-else-if="current">
          <el-descriptions :column="1" border size="small" class="dis__desc">
            <el-descriptions-item label="纠纷编号">#{{ current.id }}</el-descriptions-item>
            <el-descriptions-item label="所属项目">
              <span class="mono">{{ current.projectNo }}</span>
              <el-button link type="primary" class="dis__proj-link" @click="router.push(`/projects/${current.projectId}`)">
                查看项目
              </el-button>
            </el-descriptions-item>
            <el-descriptions-item label="发起方">{{ current.initiatorName }}</el-descriptions-item>
            <el-descriptions-item label="应诉方">{{ current.respondentName }}</el-descriptions-item>
            <el-descriptions-item label="托管金额（点）">
              <span v-if="escrow !== null" class="ig-money ig-money--accent">{{ formatPoints(escrow) }}</span>
              <span v-if="escrow !== null" class="dim">　折算参考 ≈ {{ point.cnyText(escrow) }}</span>
              <span v-else class="dim">读取中…</span>
            </el-descriptions-item>
            <el-descriptions-item label="主张金额（点）">
              {{ current.claimAmount === null ? '未填写' : formatPoints(current.claimAmount) }}
            </el-descriptions-item>
            <el-descriptions-item label="纠纷原因">{{ current.reason }}</el-descriptions-item>
            <el-descriptions-item label="补充说明">{{ current.detail || '—' }}</el-descriptions-item>
            <el-descriptions-item label="发起时间"><TimeText :value="current.createdAt" /></el-descriptions-item>
            <el-descriptions-item label="状态">
              <StatusTag :label="current.statusLabel || DISPUTE_STATUS_LABELS[current.status]" :type="disputeStatusTag(current.status)" dot />
            </el-descriptions-item>
          </el-descriptions>

          <!-- 已裁决：展示结果 -->
          <template v-if="current.status !== 'OPEN'">
            <h4 class="ig-section-title dis__h4">裁决结果</h4>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="裁决方式">
                {{ current.resolution ? DISPUTE_RESOLUTION_LABELS[current.resolution] : '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="裁决时间"><TimeText :value="current.resolvedAt" /></el-descriptions-item>
              <el-descriptions-item label="退款客户（点）">{{ formatPoints(current.refundAmount) }}</el-descriptions-item>
              <el-descriptions-item label="放款开发者（点）">{{ formatPoints(current.releaseAmount) }}</el-descriptions-item>
              <el-descriptions-item label="平台留存（点）" :span="2">{{ formatPoints(current.feeAmount) }}</el-descriptions-item>
              <el-descriptions-item label="裁决备注" :span="2">{{ current.adminNote || '—' }}</el-descriptions-item>
            </el-descriptions>
          </template>

          <!-- 仲裁中：裁决表单 -->
          <template v-else>
            <h4 class="ig-section-title dis__h4">托管分账裁决</h4>
            <el-form label-position="top" class="dis__form">
              <el-form-item label="裁决方式">
                <el-radio-group v-model="form.resolution">
                  <el-radio-button v-for="o in DISPUTE_RESOLUTION_OPTIONS" :key="o.value" :value="o.value">
                    {{ o.label }}
                  </el-radio-button>
                </el-radio-group>
              </el-form-item>

              <el-alert
                v-if="!isPartial"
                type="info"
                :closable="false"
                show-icon
                class="dis__alert"
                title="全额裁决由后端按托管点数自动分账，无需填写具体点数。"
              />

              <template v-if="isPartial">
                <div class="dis__amounts">
                  <el-form-item label="退款给客户（资源点）">
                    <el-input-number v-model="form.refundAmount" :min="0" :max="escrow ?? 9999999" :precision="0" :step="100" controls-position="right" style="width: 180px" />
                  </el-form-item>
                  <el-form-item label="放款给开发者（资源点）">
                    <el-input-number v-model="form.releaseAmount" :min="0" :max="escrow ?? 9999999" :precision="0" :step="100" controls-position="right" style="width: 180px" />
                  </el-form-item>
                </div>
                <div class="dis__quick">
                  <el-button size="small" plain @click="fillRefundOnly">全额退客户</el-button>
                  <el-button size="small" plain @click="fillReleaseOnly">全额放开发</el-button>
                  <el-button size="small" plain @click="fillHalf">五五分成</el-button>
                </div>
                <p class="dis__balance" :class="{ 'is-over': escrow !== null && sumAmount > escrow }">
                  退款 + 放款 = <strong>{{ formatPoints(sumAmount) }}</strong>
                  ／ 托管 {{ escrow === null ? '…' : formatPoints(escrow) }}
                  <template v-if="escrow !== null && sumAmount <= escrow">
                    ，差额 {{ formatPoints(remainFee ?? 0) }} 将作为平台服务费留存
                  </template>
                  <template v-else-if="escrow !== null">
                    ，已<b>超出</b>托管点数，请调整
                  </template>
                </p>
                <p class="dis__balance-cny">
                  折算参考（1 元 = {{ point.rate }} {{ point.unitLabel }}）：合计 ≈ {{ point.cnyText(sumAmount) }}
                </p>
              </template>

              <el-form-item label="裁决备注（将同步给双方，最多 500 字）">
                <el-input
                  v-model="form.note"
                  type="textarea"
                  :rows="3"
                  maxlength="500"
                  show-word-limit
                  placeholder="例如：经核实交付物完成度约 60%，按约分账……"
                />
              </el-form-item>

              <div class="dis__actions">
                <el-button @click="drawerOpen = false">取消</el-button>
                <el-button type="primary" :loading="submitting" :icon="Check" @click="submit">
                  提交裁决并分账
                </el-button>
              </div>
            </el-form>
          </template>
        </template>

        <EmptyState v-else text="纠纷详情加载失败" hint="请稍后重试或刷新列表。" icon="Flag">
          <template #action>
            <el-button plain @click="drawerOpen = false">关闭</el-button>
          </template>
        </EmptyState>
      </template>
    </el-drawer>
  </section>
</template>

<style scoped>
.dis__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
}
.dis__sel {
  width: 150px;
}
.dis__table {
  padding: var(--ig-sp-2) var(--ig-sp-4) var(--ig-sp-4);
}
.mono {
  font-family: var(--ig-font-mono);
  font-size: 12px;
}
.dim {
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
}
.proj {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.proj__link {
  align-self: flex-start;
  font-size: var(--ig-fs-xs);
  padding: 0;
  height: auto;
}
.reason {
  margin: 0;
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-700);
}
.dis__desc {
  margin-bottom: var(--ig-sp-4);
}
.dis__proj-link {
  margin-left: var(--ig-sp-2);
}
.dis__h4 {
  margin-top: var(--ig-sp-2);
}
.dis__form {
  margin-top: var(--ig-sp-3);
}
.dis__alert {
  margin-bottom: var(--ig-sp-4);
  border-radius: var(--ig-radius);
}
.dis__amounts {
  display: flex;
  gap: var(--ig-sp-4);
  flex-wrap: wrap;
}
.dis__quick {
  display: flex;
  gap: var(--ig-sp-2);
  margin: 0 0 var(--ig-sp-3);
  flex-wrap: wrap;
}
.dis__balance {
  margin: 0 0 var(--ig-sp-4);
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-500);
  background: var(--ig-card-alt);
  border: 1px dashed var(--ig-ink-200);
  border-radius: var(--ig-radius);
  padding: var(--ig-sp-2) var(--ig-sp-3);
}
.dis__balance-cny {
  margin: calc(-1 * var(--ig-sp-3)) 0 var(--ig-sp-4);
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.dis__balance.is-over {
  color: var(--ig-danger-700);
  border-color: var(--ig-danger-500, #D2544B);
  background: rgba(210, 84, 75, 0.06);
}
.dis__actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--ig-sp-2);
  margin-top: var(--ig-sp-2);
}
</style>
