<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listDevelopers } from '@/api/users'
import { CATEGORY_OPTIONS } from '@/utils/labels'
import EmptyState from '@/components/common/EmptyState.vue'
import LevelBadge from '@/components/common/LevelBadge.vue'
import Pagination from '@/components/common/Pagination.vue'
import ScoreStars from '@/components/common/ScoreStars.vue'
import type { UserView } from '@/types'

const route = useRoute()
const router = useRouter()

const SORTS = [
  { value: 'rating', label: '评分最高' },
  { value: 'orders', label: '完单最多' },
  { value: 'growth', label: '成长值最高' },
] as const

const filters = reactive({
  q: (route.query.q as string) || '',
  category: (route.query.category as string) || '',
  minRating: 0,
  sort: 'rating' as 'rating' | 'orders' | 'growth',
})

const page = ref(0)
const size = ref(8)
const loading = ref(true)
const items = ref<UserView[]>([])
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const res = await listDevelopers({
      q: filters.q.trim() || undefined,
      category: filters.category || undefined,
      minRating: filters.minRating > 0 ? filters.minRating : undefined,
      sort: filters.sort,
      page: page.value,
      size: size.value,
    })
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

watch(() => [filters.sort, filters.category, filters.minRating], search)
onMounted(load)
</script>

<template>
  <div class="ig-page market">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">开发者市场</h1>
        <p class="ig-page-head__sub">{{ total }} 位实名认证开发者，按信誉与产能择优</p>
      </div>
    </div>

    <div class="ig-card market__filter">
      <el-input
        v-model="filters.q"
        placeholder="搜索昵称或技能，如 Vue / 小程序"
        clearable
        class="market__search"
        @keyup.enter="search"
        @clear="search"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-select v-model="filters.category" class="market__sel" placeholder="擅长领域">
        <el-option label="全部领域" value="" />
        <el-option v-for="c in CATEGORY_OPTIONS" :key="c.value" :label="c.label" :value="c.value" />
      </el-select>
      <el-select v-model="filters.sort" class="market__sel">
        <el-option v-for="s in SORTS" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <div class="market__rating">
        <span class="market__rating-label">最低评分</span>
        <el-slider v-model="filters.minRating" :min="0" :max="5" :step="0.5" :marks="{ 0: '不限', 4: '4.0', 5: '5.0' }" class="market__slider" />
      </div>
      <el-button type="primary" plain @click="search">筛选</el-button>
    </div>

    <div v-if="loading" class="ig-grid ig-grid--2">
      <el-skeleton v-for="i in 4" :key="i" animated class="ig-card mcard mcard--skel">
        <template #template>
          <div style="display: flex; gap: 12px">
            <el-skeleton-item variant="circle" width="52px" height="52px" />
            <div style="flex: 1">
              <el-skeleton-item variant="h3" style="width: 40%" />
              <el-skeleton-item variant="text" style="margin-top: 10px" />
            </div>
          </div>
          <el-skeleton-item variant="text" style="margin-top: 14px" />
        </template>
      </el-skeleton>
    </div>

    <template v-else-if="items.length">
      <div class="ig-grid ig-grid--2">
        <article
          v-for="d in items"
          :key="d.id"
          class="mcard ig-card ig-card--hover"
          @click="router.push(`/developers/${d.id}`)"
        >
          <div class="mcard__head">
            <span class="ig-avatar is-lg">
              <img v-if="d.avatarUrl" :src="d.avatarUrl" :alt="d.nickname" />
              <template v-else>{{ d.nickname.slice(0, 1).toUpperCase() }}</template>
            </span>
            <div class="mcard__id">
              <div class="mcard__name-line">
                <h3 class="mcard__name ig-ellipsis">{{ d.nickname }}</h3>
                <LevelBadge :level="d.level" :name="d.levelName" size="small" />
              </div>
              <div class="mcard__score">
                <ScoreStars :value="d.devRatingAvg ?? 0" :count="d.devRatingCount" />
                <span class="mcard__completed"><el-icon><Suitcase /></el-icon>完成 {{ d.completedProjects }} 单</span>
              </div>
            </div>
          </div>
          <p class="mcard__bio ig-clamp-2">{{ d.bio || '这位开发者还没有填写简介' }}</p>
          <div v-if="d.skills.length" class="mcard__tags">
            <span v-for="t in d.skills.slice(0, 6)" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
          </div>
          <div class="mcard__foot">
            <span v-if="d.city" class="mcard__city"><el-icon><Location /></el-icon>{{ d.city }}</span>
            <span v-if="d.yearsOfExperience" class="mcard__exp">{{ d.yearsOfExperience }} 年经验</span>
            <span class="mcard__go">查看主页 <el-icon><ArrowRight /></el-icon></span>
          </div>
        </article>
      </div>
      <Pagination :page="page" :size="size" :total="total" @update:page="(v) => { page = v; load() }" />
    </template>

    <EmptyState v-else text="没有符合条件的开发者" hint="试试降低评分要求或更换关键词" icon="Avatar" />
  </div>
</template>

<style scoped>
.market__filter { padding: var(--ig-sp-4); margin-bottom: var(--ig-sp-4); display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.market__search { max-width: 280px; flex: 1 1 200px; }
.market__sel { width: 140px; }
.market__rating { display: flex; align-items: center; gap: var(--ig-sp-3); }
.market__rating-label { font-size: var(--ig-fs-sm); color: var(--ig-ink-500); white-space: nowrap; }
.market__slider { width: 180px; margin-right: var(--ig-sp-4); }

.mcard { padding: var(--ig-sp-4); cursor: pointer; display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.mcard--skel { cursor: default; }
.mcard__head { display: flex; gap: var(--ig-sp-3); min-width: 0; }
.mcard__id { flex: 1; min-width: 0; }
.mcard__name-line { display: flex; align-items: center; gap: var(--ig-sp-2); }
.mcard__name { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); min-width: 0; }
.mcard__score { display: flex; align-items: center; gap: var(--ig-sp-3); margin-top: 6px; flex-wrap: wrap; }
.mcard__completed { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.mcard__bio { margin: 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.65; min-height: 40px; }
.mcard__tags { display: flex; flex-wrap: wrap; gap: 6px; }
.mcard__foot { display: flex; align-items: center; gap: var(--ig-sp-4); margin-top: auto; padding-top: var(--ig-sp-2); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); border-top: 1px dashed var(--ig-ink-100); }
.mcard__foot span { display: inline-flex; align-items: center; gap: 4px; }
.mcard__go { margin-left: auto; color: var(--ig-primary); font-weight: 600; }
@media (max-width: 767.98px) {
  .market__slider { width: 130px; }
}
</style>
