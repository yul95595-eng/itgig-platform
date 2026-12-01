<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, CircleClose, Refresh, Search } from '@element-plus/icons-vue'
import { approveRequirement, listRequirements, rejectRequirement } from '@/api/admin'
import type { PageResult, RequirementStatus, RequirementView } from '@/types'
import { REQUIREMENT_STATUS_LABELS, optionsOf, requirementStatusTag } from '@/utils/labels'
import { formatPointBudget } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'

const loading = ref(true)
const rows = ref<RequirementView[]>([])
const total = ref(0)
const query = reactive({
  status: 'PENDING_REVIEW' as RequirementStatus | '',
  q: '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const res: PageResult<RequirementView> = await listRequirements({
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
  query.status = 'PENDING_REVIEW'
  query.q = ''
  query.page = 0
  load()
}

async function approve(row: RequirementView) {
  try {
    await ElMessageBox.confirm(
      `确认通过需求「${row.title}」？通过后将在需求大厅公开招募。`,
      '通过审核',
      { type: 'success', confirmButtonText: '通过', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await approveRequirement(row.id)
    ElMessage.success('需求已通过审核并上架')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

async function reject(row: RequirementView) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt(
      `驳回需求「${row.title}」，将通知客户修改后重新提交。`,
      '驳回审核',
      {
        inputPlaceholder: '请填写驳回原因（必填）',
        inputValidator: (v: string) => (v && v.trim() ? true : '驳回原因不能为空'),
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    reason = String(r.value ?? '').trim()
  } catch {
    return
  }
  try {
    await rejectRequirement(row.id, reason)
    ElMessage.success('需求已驳回')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(load)
</script>

<template>
  <section class="audit">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">需求审核</h1>
        <p class="ig-page-head__sub">审核客户提交的需求，通过后进入需求大厅公开招募</p>
      </div>
    </header>

    <div class="ig-card audit__toolbar">
      <el-select v-model="query.status" placeholder="全部状态" clearable class="audit__status" @change="search">
        <el-option v-for="o in optionsOf(REQUIREMENT_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-input
        v-model="query.q"
        placeholder="搜索需求标题 / 描述关键词"
        clearable
        class="audit__q"
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <div class="ig-grow" />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button :icon="Refresh" plain @click="reset">重置</el-button>
    </div>

    <div class="ig-card audit__table">
      <ListSkeleton v-if="loading" variant="table" :rows="6" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="需求标题" min-width="220">
          <template #default="{ row }">
            <div class="req-title">
              <router-link class="req-title__text" :to="`/requirements/${row.id}`" target="_blank">
                {{ row.title }}
              </router-link>
              <span class="req-title__cat">{{ row.categoryLabel }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="预算（点）" width="170">
          <template #default="{ row }">{{ formatPointBudget(row.budgetMin, row.budgetMax) }}</template>
        </el-table-column>
        <el-table-column label="发布方" width="150">
          <template #default="{ row }"><UserCell :user="row.client" :link="false" /></template>
        </el-table-column>
        <el-table-column prop="bidCount" label="投标" width="64" align="center" />
        <el-table-column prop="viewCount" label="浏览" width="64" align="center" />
        <el-table-column label="提交时间" width="110">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <StatusTag :label="row.statusLabel" :type="requirementStatusTag(row.status)" dot />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING_REVIEW'">
              <el-button link type="success" :icon="CircleCheck" @click="approve(row)">通过</el-button>
              <el-button link type="danger" :icon="CircleClose" @click="reject(row)">驳回</el-button>
            </template>
            <span v-else class="dim">—</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的需求"
        hint="切换筛选状态或清空关键词后再试；客户新提交的需求会出现在「待审核」列表中。"
        icon="Document"
      >
        <template #action>
          <el-button plain @click="reset">重置筛选</el-button>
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
.audit__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
  flex-wrap: wrap;
}
.audit__status {
  width: 150px;
}
.audit__q {
  width: 280px;
}
.audit__table {
  padding: var(--ig-sp-2) var(--ig-sp-4) var(--ig-sp-4);
}
.req-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.req-title__text {
  color: var(--ig-ink-800);
  font-weight: 600;
  text-decoration: none;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.req-title__text:hover {
  color: var(--ig-jade-600);
}
.req-title__cat {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.dim {
  color: var(--ig-ink-300);
}
@media (max-width: 767px) {
  .audit__q,
  .audit__status {
    width: 100%;
  }
}
</style>
