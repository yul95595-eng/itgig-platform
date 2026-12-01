<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listRequirements, type RequirementListQuery } from '@/api/requirements'
import { CATEGORY_OPTIONS, REQUIREMENT_STATUS_LABELS, requirementStatusTag } from '@/utils/labels'
import { formatPointBudget } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'
import type { RequirementStatus, RequirementView, RequirementSort } from '@/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const SORT_OPTIONS: { value: RequirementSort; label: string }[] = [
  { value: 'latest', label: '最新发布' },
  { value: 'mostBid', label: '投标最多' },
  { value: 'budgetDesc', label: '预算从高到低' },
  { value: 'budgetAsc', label: '预算从低到高' },
]

const STATUS_FILTER_OPTIONS: { value: RequirementStatus | ''; label: string }[] = [
  { value: '', label: '默认（在招优先）' },
  ...(Object.keys(REQUIREMENT_STATUS_LABELS) as RequirementStatus[]).map((s) => ({
    value: s,
    label: REQUIREMENT_STATUS_LABELS[s],
  })),
]

const filters = reactive({
  q: (route.query.q as string) || '',
  category: (route.query.category as string) || '',
  sort: ((route.query.sort as RequirementSort) || 'latest'),
  status: ((route.query.status as RequirementStatus) || 'OPEN') as RequirementStatus | '',
  budgetMin: '' as string,
  budgetMax: '' as string,
})

const page = ref(0)
const size = ref(10)
const loading = ref(true)
const items = ref<RequirementView[]>([])
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const query: RequirementListQuery = {
      q: filters.q.trim() || undefined,
      category: (filters.category || undefined) as RequirementListQuery['category'],
      sort: filters.sort,
      status: filters.status || undefined,
      budgetMin: filters.budgetMin ? Number(filters.budgetMin) : undefined,
      budgetMax: filters.budgetMax ? Number(filters.budgetMax) : undefined,
      page: page.value,
      size: size.value,
    }
    const res = await listRequirements(query)
    items.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 0
  void load()
}

function reset() {
  filters.q = ''
  filters.category = ''
  filters.sort = 'latest'
  filters.status = 'OPEN'
  filters.budgetMin = ''
  filters.budgetMax = ''
  search()
}

watch(
  () => [filters.category, filters.sort, filters.status],
  () => search(),
)

watch(
  () => route.query.q,
  (v) => {
    if (typeof v === 'string' && v !== filters.q) {
      filters.q = v
      search()
    }
  },
)

onMounted(load)
</script>

<template>
  <div class="ig-page hall">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">需求大厅</h1>
        <p class="ig-page-head__sub">{{ total }} 条需求，找到适合你的那一单</p>
      </div>
      <el-button
        v-if="auth.isClient"
        type="primary"
        round
        @click="router.push('/requirements/new')"
      >
        <el-icon style="margin-right: 6px"><Plus /></el-icon>发布需求
      </el-button>
    </div>

    <!-- 筛选栏 -->
    <div class="hall__filter ig-card">
      <div class="hall__filter-row">
        <el-input
          v-model="filters.q"
          placeholder="搜索需求标题或描述关键词"
          clearable
          class="hall__search"
          @keyup.enter="search"
          @clear="search"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="filters.category" class="hall__sel" placeholder="全部分类">
          <el-option label="全部分类" value="" />
          <el-option v-for="c in CATEGORY_OPTIONS" :key="c.value" :label="c.label" :value="c.value" />
        </el-select>
        <el-select v-model="filters.status" class="hall__sel" placeholder="状态">
          <el-option v-for="s in STATUS_FILTER_OPTIONS" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
        <el-select v-model="filters.sort" class="hall__sel" placeholder="排序">
          <el-option v-for="s in SORT_OPTIONS" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
      </div>
      <div class="hall__filter-row hall__filter-row--2">
        <span class="hall__filter-label">预算区间（资源点）</span>
        <el-input v-model="filters.budgetMin" class="hall__budget" placeholder="最低点数" clearable />
        <span class="hall__tilde">—</span>
        <el-input v-model="filters.budgetMax" class="hall__budget" placeholder="最高点数" clearable />
        <el-button type="primary" plain @click="search">
          <el-icon style="margin-right: 4px"><Filter /></el-icon>筛选
        </el-button>
        <el-button text @click="reset">重置</el-button>
      </div>
    </div>

    <!-- 列表 -->
    <div v-if="loading" class="hall__list">
      <el-skeleton v-for="i in 5" :key="i" animated class="req-row req-row--skel">
        <template #template>
          <el-skeleton-item variant="h3" style="width: 45%" />
          <el-skeleton-item variant="text" style="margin-top: 12px; width: 90%" />
          <el-skeleton-item variant="text" style="margin-top: 10px; width: 30%" />
        </template>
      </el-skeleton>
    </div>

    <div v-else-if="items.length" class="hall__list">
      <article
        v-for="r in items"
        :key="r.id"
        class="req-row ig-card ig-card--hover"
        @click="router.push(`/requirements/${r.id}`)"
      >
        <div class="req-row__main">
          <div class="req-row__title-line">
            <h3 class="req-row__title ig-ellipsis">{{ r.title }}</h3>
            <StatusTag :label="r.statusLabel" :type="requirementStatusTag(r.status)" size="small" dot />
            <span class="ig-role-chip">{{ r.categoryLabel }}</span>
          </div>
          <p class="req-row__desc ig-clamp-2">{{ r.description }}</p>
          <div v-if="r.skillTags.length" class="req-row__tags">
            <span v-for="t in r.skillTags.slice(0, 6)" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
          </div>
          <div class="req-row__foot">
            <span class="ig-money ig-money--accent req-row__budget">{{ formatPointBudget(r.budgetMin, r.budgetMax) }}</span>
            <span v-if="r.expectedDays" class="req-row__meta"><el-icon><Clock /></el-icon>{{ r.expectedDays }} 天工期</span>
            <span class="req-row__meta"><el-icon><Tickets /></el-icon>{{ r.bidCount }} 投标</span>
            <span class="req-row__meta"><el-icon><View /></el-icon>{{ r.viewCount }} 浏览</span>
            <span class="req-row__time"><TimeText :value="r.publishedAt || r.createdAt" /></span>
          </div>
        </div>
        <div class="req-row__side">
          <UserCell :user="r.client" :size="'small'" />
          <el-button
            v-if="r.canBid"
            type="primary"
            round
            size="small"
            class="req-row__bid"
            @click.stop="router.push(`/requirements/${r.id}`)"
          >
            去投标
          </el-button>
        </div>
      </article>
      <Pagination :page="page" :size="size" :total="total" @update:page="(v) => { page = v; load() }" />
    </div>

    <EmptyState v-else text="没有符合条件的需求" hint="换个关键词或清空筛选条件试试">
      <template #action>
        <el-button round @click="reset">清空筛选</el-button>
      </template>
    </EmptyState>
  </div>
</template>

<style scoped>
.hall__filter { padding: var(--ig-sp-4); margin-bottom: var(--ig-sp-4); }
.hall__filter-row { display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.hall__filter-row--2 { margin-top: var(--ig-sp-3); }
.hall__search { max-width: 320px; flex: 1 1 220px; }
.hall__sel { width: 150px; }
.hall__filter-label { font-size: var(--ig-fs-sm); color: var(--ig-ink-500); }
.hall__budget { width: 110px; }
.hall__tilde { color: var(--ig-ink-400); }

.hall__list { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.req-row { display: flex; gap: var(--ig-sp-4); padding: var(--ig-sp-4); cursor: pointer; align-items: flex-start; }
.req-row--skel { cursor: default; display: block; }
.req-row__main { flex: 1; min-width: 0; }
.req-row__title-line { display: flex; align-items: center; gap: var(--ig-sp-2); flex-wrap: wrap; }
.req-row__title { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); min-width: 120px; }
.req-row__desc { margin: var(--ig-sp-2) 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.65; }
.req-row__tags { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: var(--ig-sp-2); }
.req-row__foot { display: flex; align-items: center; gap: var(--ig-sp-4); flex-wrap: wrap; }
.req-row__budget { font-size: var(--ig-fs-md); }
.req-row__meta { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.req-row__time { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); margin-left: auto; }
.req-row__side { display: flex; flex-direction: column; align-items: flex-end; gap: var(--ig-sp-3); flex-shrink: 0; }
.req-row__bid { margin-top: var(--ig-sp-2); }

@media (max-width: 767.98px) {
  .hall__sel { width: 116px; }
  .req-row { flex-direction: column; }
  .req-row__side { flex-direction: row; width: 100%; justify-content: space-between; align-items: center; }
  .req-row__time { margin-left: 0; }
}
</style>
