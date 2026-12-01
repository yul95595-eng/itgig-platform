<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, CircleClose, Refresh, Search } from '@element-plus/icons-vue'
import { approveRechargeOrder, listRechargeOrders, rejectRechargeOrder } from '@/api/admin'
import type { AdminRechargeOrderView, PageResult, RechargeOrderStatus } from '@/types'
import {
  RECHARGE_CONFIRMED_BY_LABELS, RECHARGE_ORDER_STATUS_LABELS,
  optionsOf, rechargeOrderStatusTag,
} from '@/utils/labels'
import { formatMoney, formatPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'

const loading = ref(true)
const rows = ref<AdminRechargeOrderView[]>([])
const total = ref(0)
const query = reactive({
  status: 'PENDING' as RechargeOrderStatus | '',
  q: '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const res: PageResult<AdminRechargeOrderView> = await listRechargeOrders({
      status: query.status || undefined,
      q: query.q.trim() || undefined,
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

function reset() {
  query.status = 'PENDING'
  query.q = ''
  search()
}

async function approve(row: AdminRechargeOrderView) {
  try {
    await ElMessageBox.confirm(
      `确认充值订单 ${row.orderNo}（用户「${row.user.nickname}」）已收到微信支付 ${formatMoney(row.amountCny)}？` +
        `通过后 ${formatPoints(row.points)} 将计入用户余额并记录充值流水（沙箱环境模拟收款，不产生真实资金流转）。`,
      '通过充值订单',
      { type: 'success', confirmButtonText: '确认到账', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await approveRechargeOrder(row.id)
    ElMessage.success('充值订单已通过，点数已到账')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

async function reject(row: AdminRechargeOrderView) {
  let remark = ''
  try {
    const r = await ElMessageBox.prompt(
      `驳回充值订单 ${row.orderNo}（${formatPoints(row.points)}，应付 ${formatMoney(row.amountCny)}），` +
        '驳回后订单关闭，用户可重新发起充值。',
      '驳回充值订单',
      {
        inputPlaceholder: '请填写驳回原因（必填，将展示给用户）',
        inputValidator: (v: string) => (v && v.trim() ? true : '驳回原因不能为空'),
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    remark = String(r.value ?? '').trim()
  } catch {
    return
  }
  try {
    await rejectRechargeOrder(row.id, remark)
    ElMessage.success('充值订单已驳回')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(load)
</script>

<template>
  <section class="rct">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">充值订单</h1>
        <p class="ig-page-head__sub">审核用户创建的充值订单：核对微信转账凭证后通过到账，或驳回并说明原因</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div class="ig-card rct__toolbar">
      <el-select v-model="query.status" placeholder="全部状态" clearable class="rct__sel" @change="search">
        <el-option v-for="o in optionsOf(RECHARGE_ORDER_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-input
        v-model="query.q"
        placeholder="搜索订单号 / 用户昵称"
        clearable
        class="rct__kw"
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button plain @click="reset">重置</el-button>
      <div class="ig-grow" />
      <span class="dim">共 {{ total }} 笔订单</span>
    </div>

    <div class="ig-card rct__table">
      <ListSkeleton v-if="loading" variant="table" :rows="5" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column label="订单号" width="170">
          <template #default="{ row }"><span class="mono">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column label="用户" width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.user.nickname }}</template>
        </el-table-column>
        <el-table-column label="充值点数" width="136" align="right">
          <template #default="{ row }">
            <span class="ig-money ig-money--accent" :title="`应付 ${formatMoney(row.amountCny)}（1 元 = ${row.exchangeRate} 点）`">{{ formatPoints(row.points) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="应付人民币" width="120" align="right">
          <template #default="{ row }">
            <span class="ig-money">{{ formatMoney(row.amountCny) }}</span>
            <span class="dim">　@{{ row.exchangeRate }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="row.statusLabel || RECHARGE_ORDER_STATUS_LABELS[row.status as RechargeOrderStatus]" :type="rechargeOrderStatusTag(row.status)" dot />
          </template>
        </el-table-column>
        <el-table-column label="到账方式" width="130">
          <template #default="{ row }">
            <span v-if="row.confirmedBy">{{ RECHARGE_CONFIRMED_BY_LABELS[row.confirmedBy] || row.confirmedBy }}</span>
            <span v-else class="dim">—</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="150" show-overflow-tooltip>
          <template #default="{ row }"><span class="dim">{{ row.note || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="创建时间" width="110">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="到账时间" width="110">
          <template #default="{ row }"><TimeText :value="row.paidAt" /></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button link type="success" :icon="CircleCheck" @click="approve(row)">通过</el-button>
              <el-button link type="danger" :icon="CircleClose" @click="reject(row)">驳回</el-button>
            </template>
            <span v-else class="dim">已处理</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的充值订单"
        hint="默认展示「待支付」队列；用户在钱包页创建充值订单后进入此处等待核对。"
        icon="Wallet"
      />

      <Pagination
        v-if="total > 0"
        :page="query.page"
        :size="query.size"
        :total="total"
        @update:page="(v: number) => { query.page = v; load() }"
      />
    </div>
  </section>
</template>

<style scoped>
.rct__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
}
.rct__sel {
  width: 150px;
}
.rct__kw {
  width: 240px;
}
.rct__table {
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
</style>
