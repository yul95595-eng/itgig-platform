<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh, Search, View } from '@element-plus/icons-vue'
import { listProjects } from '@/api/admin'
import type { PageResult, ProjectStatus, ProjectView } from '@/types'
import { PROJECT_STATUS_LABELS, optionsOf, projectStatusTag } from '@/utils/labels'
import { formatPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'

const router = useRouter()
const loading = ref(true)
const rows = ref<ProjectView[]>([])
const total = ref(0)
const query = reactive({
  status: '' as ProjectStatus | '',
  q: '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const res: PageResult<ProjectView> = await listProjects({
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
  query.status = ''
  query.q = ''
  search()
}

onMounted(load)
</script>

<template>
  <section class="ap">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">项目查询</h1>
        <p class="ig-page-head__sub">全平台成交项目总览：托管金额、分账构成与执行进度</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <div class="ig-card ap__toolbar">
      <el-select v-model="query.status" placeholder="全部状态" clearable class="ap__sel" @change="search">
        <el-option v-for="o in optionsOf(PROJECT_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-input
        v-model="query.q"
        placeholder="按项目标题或编号搜索"
        clearable
        class="ap__kw"
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button plain @click="reset">重置</el-button>
      <div class="ig-grow" />
      <span class="dim">共 {{ total }} 个项目</span>
    </div>

    <div class="ig-card ap__table">
      <ListSkeleton v-if="loading" variant="table" :rows="6" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="项目编号" width="150">
          <template #default="{ row }"><span class="mono">{{ row.projectNo }}</span></template>
        </el-table-column>
        <el-table-column label="项目标题" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <el-button link type="primary" class="ap__title" @click="router.push(`/projects/${row.id}`)">
              {{ row.title }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="客户" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.client.nickname }}</template>
        </el-table-column>
        <el-table-column label="开发者" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.developer.nickname }}</template>
        </el-table-column>
        <el-table-column label="成交价（点）" width="120" align="right">
          <template #default="{ row }">{{ formatPoints(row.agreedPrice) }}</template>
        </el-table-column>
        <el-table-column label="托管金额（点）" width="130" align="right">
          <template #default="{ row }">
            <span class="ig-money ig-money--accent">{{ formatPoints(row.escrowAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="平台费（点）" width="115" align="right">
          <template #default="{ row }">{{ formatPoints(row.platformFee) }}</template>
        </el-table-column>
        <el-table-column label="开发者所得（点）" width="135" align="right">
          <template #default="{ row }">
            <span class="ig-money ig-money--in">{{ formatPoints(row.developerIncome) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <StatusTag
              :label="row.statusLabel || PROJECT_STATUS_LABELS[row.status as ProjectStatus]"
              :type="projectStatusTag(row.status)"
              dot
            />
          </template>
        </el-table-column>
        <el-table-column label="进度" width="140">
          <template #default="{ row }">
            <el-progress :percentage="row.progress" :stroke-width="8" />
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="112">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :icon="View" @click="router.push(`/projects/${row.id}`)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的项目"
        hint="调整状态或关键词后重试；项目由客户选定投标并托管付款后生成。"
        icon="Briefcase"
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
.ap__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
  flex-wrap: wrap;
}
.ap__sel {
  width: 150px;
}
.ap__kw {
  width: 260px;
}
.ap__table {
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
.ap__title {
  font-size: var(--ig-fs-sm);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}
</style>
