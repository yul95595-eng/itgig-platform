<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { listTransactions } from '@/api/admin'
import type { PageResult, TransactionType, TransactionView } from '@/types'
import { TXN_TYPE_LABELS, optionsOf } from '@/utils/labels'
import { formatMoney, formatPoints, formatSignedPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'

const router = useRouter()
const loading = ref(true)
const rows = ref<TransactionView[]>([])
const total = ref(0)
const query = reactive({
  userIdText: '',
  type: '' as TransactionType | '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const trimmed = query.userIdText.trim()
    let userId: number | undefined
    if (trimmed) {
      const n = Number(trimmed)
      if (!Number.isInteger(n) || n <= 0) {
        ElMessage.warning('用户 ID 需为正整数')
        loading.value = false
        return
      }
      userId = n
    }
    const res: PageResult<TransactionView> = await listTransactions({
      userId,
      type: query.type || undefined,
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
  query.userIdText = ''
  query.type = ''
  search()
}

onMounted(load)
</script>

<template>
  <section class="at">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">点数流水查询</h1>
        <p class="ig-page-head__sub">全平台账户变动明细：充值、托管、结算、提现与系统调整（均为资源点）</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div class="ig-card at__toolbar">
      <el-input
        v-model="query.userIdText"
        placeholder="按用户 ID 过滤"
        clearable
        class="at__uid"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select v-model="query.type" placeholder="全部类型" clearable class="at__sel" @change="search">
        <el-option v-for="o in optionsOf(TXN_TYPE_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button plain @click="reset">重置</el-button>
      <div class="ig-grow" />
      <span class="dim">共 {{ total }} 条流水</span>
    </div>

    <div class="ig-card at__table">
      <ListSkeleton v-if="loading" variant="table" :rows="6" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="72" />
        <el-table-column label="流水号" width="170">
          <template #default="{ row }"><span class="mono">{{ row.txnNo }}</span></template>
        </el-table-column>
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag
              :type="row.direction === 'IN' ? 'success' : 'warning'"
              effect="plain"
              size="small"
              class="at__type"
            >
              {{ row.typeLabel || TXN_TYPE_LABELS[row.type as TransactionType] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="变动点数" width="150" align="right">
          <template #default="{ row }">
            <span
              :class="row.direction === 'IN' ? 'ig-money ig-money--in' : 'ig-money ig-money--out'"
              :title="`折算参考 ≈ ${formatMoney(row.amountCny)}`"
            >
              {{ formatSignedPoints(row.amount, row.direction) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="余额快照（点）" width="150" align="right">
          <template #default="{ row }">{{ formatPoints(row.balanceAfter) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <StatusTag
              :label="row.status === 'SUCCESS' ? '成功' : row.status === 'PENDING' ? '处理中' : '失败'"
              :type="row.status === 'SUCCESS' ? 'success' : row.status === 'PENDING' ? 'warning' : 'danger'"
            />
          </template>
        </el-table-column>
        <el-table-column label="关联项目" width="100">
          <template #default="{ row }">
            <el-button v-if="row.projectId" link type="primary" @click="router.push(`/projects/${row.projectId}`)">
              查看
            </el-button>
            <span v-else class="dim">—</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '—' }}</template>
        </el-table-column>
        <el-table-column label="时间" width="112">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的流水"
        hint="可清空用户 ID 与类型筛选，查看全平台点数流水。"
        icon="Histogram"
      >
        <template #action>
          <el-button plain @click="reset">清空筛选条件</el-button>
        </template>
      </EmptyState>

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
.at__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
  flex-wrap: wrap;
}
.at__uid {
  width: 180px;
}
.at__sel {
  width: 170px;
}
.at__table {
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
.at__type {
  border-radius: var(--ig-radius-sm, 6px);
}
</style>
