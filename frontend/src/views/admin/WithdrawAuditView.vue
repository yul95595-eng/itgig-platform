<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, CircleClose, Refresh, Search } from '@element-plus/icons-vue'
import { approveWithdrawal, listWithdrawals, rejectWithdrawal } from '@/api/admin'
import type { PageResult, WithdrawMethod, WithdrawStatus, WithdrawView } from '@/types'
import { WITHDRAW_METHOD_LABELS, WITHDRAW_STATUS_LABELS, optionsOf, withdrawStatusTag } from '@/utils/labels'
import { formatMoney, formatPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'

const loading = ref(true)
const rows = ref<WithdrawView[]>([])
const total = ref(0)
const query = reactive({
  status: 'PENDING' as WithdrawStatus | '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const res: PageResult<WithdrawView> = await listWithdrawals({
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

async function approve(row: WithdrawView) {
  try {
    await ElMessageBox.confirm(
      `确认通过提现申请 #${row.id}？申请 ${formatPoints(row.points)}，手续费 ${formatPoints(row.feePoints)}，实际出金 ${formatPoints(row.actualPoints)}（按汇率 1 元 = ${row.exchangeRate} 点折合 ${formatMoney(row.actualCny)}）。` +
        '通过后系统将扣减冻结点数并记录出金流水（沙箱环境模拟打款）。',
      '通过提现审核',
      { type: 'success', confirmButtonText: '确认打款', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await approveWithdrawal(row.id)
    ElMessage.success('提现已通过并完成出金')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

async function reject(row: WithdrawView) {
  let remark = ''
  try {
    const r = await ElMessageBox.prompt(
      `驳回提现申请 #${row.id}（${formatPoints(row.points)}），冻结点数将自动退回用户余额。`,
      '驳回提现',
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
    await rejectWithdrawal(row.id, remark)
    ElMessage.success('提现申请已驳回，冻结点数已退回')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(load)
</script>

<template>
  <section class="wdt">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">提现审核</h1>
        <p class="ig-page-head__sub">审核用户提现申请，通过后按沙箱流程模拟打款并扣减冻结金额</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div class="ig-card wdt__toolbar">
      <el-select v-model="query.status" placeholder="全部状态" clearable class="wdt__sel" @change="search">
        <el-option v-for="o in optionsOf(WITHDRAW_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <div class="ig-grow" />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
    </div>

    <div class="ig-card wdt__table">
      <ListSkeleton v-if="loading" variant="table" :rows="5" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="单号" width="72">
          <template #default="{ row }"><span class="mono">#{{ row.id }}</span></template>
        </el-table-column>
        <el-table-column label="提现点数" width="136" align="right">
          <template #default="{ row }">
            <span class="ig-money ig-money--accent" :title="`折合 ${formatMoney(row.amountCny)}（1 元 = ${row.exchangeRate} 点）`">{{ formatPoints(row.points) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="手续费（点）" width="118" align="right">
          <template #default="{ row }">{{ formatPoints(row.feePoints) }}</template>
        </el-table-column>
        <el-table-column label="实际出金" width="136" align="right">
          <template #default="{ row }">
            <span class="ig-money ig-money--in" :title="`折合 ${formatMoney(row.actualCny)}`">{{ formatPoints(row.actualPoints) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="方式 / 账户" min-width="200">
          <template #default="{ row }">
            <div class="acct">
              <span class="acct__method">{{ row.methodLabel || WITHDRAW_METHOD_LABELS[row.method as WithdrawMethod] }}</span>
              <span class="acct__info">{{ row.accountInfo }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="收款人" width="100">
          <template #default="{ row }">{{ row.realName }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="row.statusLabel || WITHDRAW_STATUS_LABELS[row.status as WithdrawStatus]" :type="withdrawStatusTag(row.status)" dot />
          </template>
        </el-table-column>
        <el-table-column label="申请时间" width="110">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="处理时间" width="110">
          <template #default="{ row }"><TimeText :value="row.processedAt" /></template>
        </el-table-column>
        <el-table-column label="审核备注" min-width="150" show-overflow-tooltip>
          <template #default="{ row }"><span class="dim">{{ row.adminRemark || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button link type="success" :icon="CircleCheck" @click="approve(row)">打款</el-button>
              <el-button link type="danger" :icon="CircleClose" @click="reject(row)">驳回</el-button>
            </template>
            <span v-else class="dim">已处理</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的提现申请"
        hint="默认展示「待审核」队列；切换到其他状态可查看历史申请。"
        icon="Money"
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
.wdt__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
}
.wdt__sel {
  width: 150px;
}
.wdt__table {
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
.acct {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.acct__method {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.acct__info {
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-700);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
