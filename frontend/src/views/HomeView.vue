<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listRequirements } from '@/api/requirements'
import { listDevelopers } from '@/api/users'
import { formatPointBudget, num } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import EmptyState from '@/components/common/EmptyState.vue'
import LevelBadge from '@/components/common/LevelBadge.vue'
import TimeText from '@/components/common/TimeText.vue'
import type { RequirementView, UserView } from '@/types'

const router = useRouter()
const auth = useAuthStore()

const latest = ref<RequirementView[]>([])
const latestLoading = ref(true)
const stars = ref<UserView[]>([])
const starsLoading = ref(true)
const openCount = ref<number | null>(null)
const devCount = ref<number | null>(null)

const heroTitle = computed(() =>
  auth.isLoggedIn ? `你好，${auth.user?.nickname ?? ''}，今天想接点什么？` : '把 IT 需求交给靠谱的开发者',
)

async function loadLatest() {
  latestLoading.value = true
  try {
    const res = await listRequirements({ status: 'OPEN', sort: 'latest', page: 0, size: 6 })
    latest.value = res.content
    openCount.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
  } finally {
    latestLoading.value = false
  }
}

async function loadStars() {
  starsLoading.value = true
  try {
    const res = await listDevelopers({ sort: 'rating', page: 0, size: 4 })
    stars.value = res.content
    devCount.value = res.totalElements
  } catch {
    /* ignore */
  } finally {
    starsLoading.value = false
  }
}

onMounted(() => {
  void loadLatest()
  void loadStars()
})

const steps = [
  { icon: 'EditPen', title: '发布需求', desc: '描述功能与资源点预算，提交后平台快速审核' },
  { icon: 'Promotion', title: '开发者投标', desc: '实名开发者以点数报价交方案，择优沟通' },
  { icon: 'Lock', title: '托管付款', desc: '客户资源点进入平台托管，开工更安心' },
  { icon: 'Checked', title: '验收结算', desc: '交付审阅通过即结算，双向评价沉淀信誉' },
]

function goHall() { router.push('/requirements') }
</script>

<template>
  <div class="ig-page home">
    <!-- ============ Hero ============ -->
    <section class="hero">
      <div class="ig-hero-grid" aria-hidden="true" />
      <div class="hero__inner">
        <div class="hero__text">
          <span class="hero__kicker">IT众包 · 资金托管 · 双向信誉</span>
          <h1 class="hero__title">{{ heroTitle }}</h1>
          <p class="hero__sub">
            ITGig 智接连接企业需求与开发者产能：发布、投标、托管、交付、结算、评价，一个平台完成外包全流程。
          </p>
          <div class="hero__cta">
            <el-button type="primary" size="large" round @click="goHall">
              <el-icon style="margin-right: 6px"><Search /></el-icon>逛需求大厅
            </el-button>
            <el-button
              v-if="auth.isClient || !auth.isLoggedIn"
              size="large"
              round
              @click="router.push(auth.isLoggedIn ? '/requirements/new' : '/register')"
            >
              发布需求
            </el-button>
            <el-button
              v-if="!auth.isLoggedIn"
              text
              size="large"
              @click="router.push('/register')"
            >
              成为开发者 →
            </el-button>
          </div>
          <div class="hero__stats">
            <div class="hero__stat">
              <b>{{ openCount === null ? '—' : openCount }}</b>
              <span>在招需求</span>
            </div>
            <div class="hero__stat-divider" />
            <div class="hero__stat">
              <b>{{ devCount === null ? '—' : devCount }}</b>
              <span>入驻开发者</span>
            </div>
            <div class="hero__stat-divider" />
            <div class="hero__stat">
              <b>10%</b>
              <span>平台服务费起</span>
            </div>
          </div>
        </div>

        <div class="hero__visual" aria-hidden="true">
          <div class="hero__card hero__card--a">
            <p class="hero__card-tag">需求</p>
            <p class="hero__card-title">企业官网重构</p>
            <p class="hero__card-money ig-money">8,000 – 15,000 点</p>
            <div class="ig-flex ig-gap-2"><span class="ig-role-chip ig-role-chip--dev">Vue3</span><span class="ig-role-chip ig-role-chip--dev">SEO</span></div>
          </div>
          <div class="hero__card hero__card--b">
            <p class="hero__card-tag">投标</p>
            <p class="hero__card-title">李同学 · Lv4</p>
            <p class="hero__card-money ig-money ig-money--in">+12,000 点</p>
            <div class="ig-flex ig-gap-2"><span class="ig-dot ig-dot--jade" />5.0 分 · 28 单</div>
          </div>
          <div class="hero__card hero__card--c">
            <p class="hero__card-tag">托管</p>
            <p class="hero__card-title">资金已锁定</p>
            <div class="hero__shield"><el-icon :size="22"><Lock /></el-icon></div>
          </div>
        </div>
      </div>
    </section>

    <!-- ============ 流程 ============ -->
    <section class="home__block">
      <h2 class="ig-section-title">四步完成一次外包协作</h2>
      <div class="ig-grid ig-grid--4 steps">
        <div v-for="(s, i) in steps" :key="s.title" class="step ig-card ig-card--hover">
          <span class="step__no">0{{ i + 1 }}</span>
          <span class="step__ic"><el-icon :size="20"><component :is="s.icon" /></el-icon></span>
          <p class="step__title">{{ s.title }}</p>
          <p class="step__desc">{{ s.desc }}</p>
        </div>
      </div>
    </section>

    <!-- ============ 最新需求 ============ -->
    <section class="home__block">
      <div class="ig-flex-between home__block-head">
        <h2 class="ig-section-title" style="margin: 0">最新在招需求</h2>
        <el-button text type="primary" @click="goHall">进入大厅 <el-icon><ArrowRight /></el-icon></el-button>
      </div>
      <div v-if="latestLoading" class="ig-grid ig-grid--2">
        <el-skeleton v-for="i in 4" :key="i" animated class="ig-card req-skel">
          <template #template><el-skeleton-item variant="h3" style="width: 60%" /><el-skeleton-item variant="text" style="margin-top: 12px" /><el-skeleton-item variant="text" style="margin-top: 8px; width: 80%" /></template>
        </el-skeleton>
      </div>
      <div v-else-if="latest.length" class="ig-grid ig-grid--2">
        <article
          v-for="r in latest"
          :key="r.id"
          class="req-card ig-card ig-card--hover"
          @click="router.push(`/requirements/${r.id}`)"
        >
          <div class="req-card__top">
            <h3 class="req-card__title ig-ellipsis">{{ r.title }}</h3>
            <span class="ig-role-chip">{{ r.categoryLabel }}</span>
          </div>
          <p class="req-card__desc ig-clamp-2">{{ r.description }}</p>
          <div v-if="r.skillTags.length" class="req-card__tags">
            <span v-for="t in r.skillTags.slice(0, 4)" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
          </div>
          <div class="req-card__foot">
            <span class="ig-money ig-money--accent req-card__budget">{{ formatPointBudget(r.budgetMin, r.budgetMax) }}</span>
            <span class="req-card__meta"><el-icon><Tickets /></el-icon>{{ r.bidCount }} 投标</span>
            <span class="req-card__meta"><el-icon><View /></el-icon>{{ r.viewCount }}</span>
            <TimeText :value="r.publishedAt || r.createdAt" class="req-card__time" />
          </div>
        </article>
      </div>
      <EmptyState v-else text="暂无在招需求" hint="发布第一个需求，让开发者来抢单" icon="Promotion">
        <template #action>
          <el-button type="primary" round @click="router.push('/requirements/new')">去发布需求</el-button>
        </template>
      </EmptyState>
    </section>

    <!-- ============ 明星开发者 ============ -->
    <section class="home__block home__block--last">
      <div class="ig-flex-between home__block-head">
        <h2 class="ig-section-title" style="margin: 0">口碑开发者</h2>
        <el-button text type="primary" @click="router.push('/developers')">开发者市场 <el-icon><ArrowRight /></el-icon></el-button>
      </div>
      <div v-if="starsLoading" class="ig-grid ig-grid--4">
        <el-skeleton v-for="i in 4" :key="i" animated class="ig-card dev-skel">
          <template #template><el-skeleton-item variant="circle" width="44px" height="44px" /><el-skeleton-item variant="text" style="margin-top: 12px; width: 50%" /><el-skeleton-item variant="text" style="margin-top: 8px" /></template>
        </el-skeleton>
      </div>
      <div v-else-if="stars.length" class="ig-grid ig-grid--4">
        <article
          v-for="d in stars"
          :key="d.id"
          class="dev-card ig-card ig-card--hover"
          @click="router.push(`/developers/${d.id}`)"
        >
          <div class="dev-card__head">
            <span class="ig-avatar">
              <img v-if="d.avatarUrl" :src="d.avatarUrl" :alt="d.nickname" />
              <template v-else>{{ d.nickname.slice(0, 1).toUpperCase() }}</template>
            </span>
            <div class="dev-card__id">
              <p class="dev-card__name ig-ellipsis">{{ d.nickname }}</p>
              <LevelBadge :level="d.level" :name="d.levelName" size="small" />
            </div>
          </div>
          <p class="dev-card__bio ig-clamp-2">{{ d.bio || '这位开发者还没有填写简介' }}</p>
          <div v-if="d.skills.length" class="dev-card__tags">
            <span v-for="t in d.skills.slice(0, 3)" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
          </div>
          <div class="dev-card__foot">
            <span class="dev-card__score"><el-icon color="#D98E2B"><Star /></el-icon>{{ d.devRatingAvg ? num(d.devRatingAvg).toFixed(1) : '—' }}</span>
            <span class="ig-text-dim">完成 {{ d.completedProjects }} 单</span>
          </div>
        </article>
      </div>
      <EmptyState v-else text="暂无开发者数据" icon="Avatar" />
    </section>
  </div>
</template>

<style scoped>
.home { padding-bottom: 0; }

/* ---------- Hero ---------- */
.hero {
  position: relative;
  overflow: hidden;
  border-radius: var(--ig-radius-xl);
  background: linear-gradient(135deg, #0E5C4A 0%, var(--ig-jade-600) 46%, var(--ig-jade-500) 70%, #1D9B7E 100%);
  color: #fff;
  padding: var(--ig-sp-8) var(--ig-sp-6);
}
.hero__inner {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: var(--ig-sp-8);
  align-items: center;
  max-width: 1080px;
  margin: 0 auto;
}
.hero__kicker {
  display: inline-block;
  font-size: var(--ig-fs-xs);
  font-weight: 600;
  letter-spacing: 0.08em;
  padding: 4px 12px;
  border-radius: var(--ig-radius-pill);
  background: rgba(255, 255, 255, 0.14);
  border: 1px solid rgba(255, 255, 255, 0.22);
}
.hero__title { font-size: clamp(26px, 3.2vw, 40px); line-height: 1.25; font-weight: 800; margin: var(--ig-sp-4) 0; }
.hero__sub { color: rgba(255, 255, 255, 0.85); line-height: 1.7; max-width: 520px; margin: 0 0 var(--ig-sp-5); }
.hero__cta { display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.hero__cta :deep(.el-button--large.is-text) { color: rgba(255, 255, 255, 0.9); }
.hero__cta :deep(.el-button--large.is-text:hover) { color: #fff; background: rgba(255, 255, 255, 0.12); }
.hero__cta :deep(.el-button--default:not(.is-text)) { font-weight: 600; }
.hero__stats { display: flex; align-items: center; gap: var(--ig-sp-5); margin-top: var(--ig-sp-6); }
.hero__stat b { display: block; font-size: var(--ig-fs-xl); font-weight: 800; }
.hero__stat span { font-size: var(--ig-fs-xs); color: rgba(255, 255, 255, 0.72); }
.hero__stat-divider { width: 1px; height: 30px; background: rgba(255, 255, 255, 0.22); }

.hero__visual { position: relative; height: 300px; }
.hero__card {
  position: absolute;
  width: 210px;
  background: rgba(255, 255, 255, 0.96);
  color: var(--ig-ink-800);
  border-radius: var(--ig-radius-lg);
  padding: var(--ig-sp-4);
  box-shadow: 0 16px 40px rgba(4, 40, 32, 0.35);
}
.hero__card--a { left: 6%; top: 8%; transform: rotate(-4deg); }
.hero__card--b { left: 44%; top: 34%; transform: rotate(3deg); }
.hero__card--c { left: 18%; top: 58%; transform: rotate(2deg); width: 170px; }
.hero__card-tag { margin: 0; font-size: 11px; color: var(--ig-jade-600); font-weight: 700; letter-spacing: 0.08em; }
.hero__card-title { margin: 4px 0; font-weight: 700; }
.hero__card-money { margin: 0 0 6px; font-weight: 700; }
.hero__shield { display: grid; place-items: center; color: var(--ig-jade-600); }
.hero__card :deep(.ig-role-chip) { font-size: 11px; }

/* ---------- 区块 ---------- */
.home__block { margin-top: var(--ig-sp-8); }
.home__block--last { margin-bottom: var(--ig-sp-4); }
.home__block-head { align-items: baseline; }

.steps { margin-top: var(--ig-sp-4); }
.step { position: relative; padding: var(--ig-sp-5); }
.step__no {
  position: absolute; right: var(--ig-sp-4); top: var(--ig-sp-3);
  font-size: 22px; font-weight: 900; color: var(--ig-ink-100);
}
.step__ic {
  display: grid; place-items: center; width: 42px; height: 42px;
  border-radius: var(--ig-radius); background: var(--ig-jade-50); color: var(--ig-jade-600);
}
.step__title { margin: var(--ig-sp-3) 0 4px; font-weight: 700; color: var(--ig-ink-900); }
.step__desc { margin: 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.6; }

.req-skel, .dev-skel { border-radius: var(--ig-radius-lg); padding: var(--ig-sp-4); }
.req-card { padding: var(--ig-sp-4); cursor: pointer; display: flex; flex-direction: column; gap: var(--ig-sp-2); }
.req-card__top { display: flex; align-items: center; justify-content: space-between; gap: var(--ig-sp-2); }
.req-card__title { margin: 0; font-size: var(--ig-fs-md); font-weight: 700; color: var(--ig-ink-900); min-width: 0; }
.req-card__desc { margin: 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.6; }
.req-card__tags { display: flex; flex-wrap: wrap; gap: 6px; }
.req-card__foot { display: flex; align-items: center; gap: var(--ig-sp-4); margin-top: auto; padding-top: var(--ig-sp-2); }
.req-card__budget { margin-right: auto; }
.req-card__meta { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }

.dev-card { padding: var(--ig-sp-4); cursor: pointer; display: flex; flex-direction: column; gap: var(--ig-sp-2); }
.dev-card__head { display: flex; align-items: center; gap: var(--ig-sp-3); min-width: 0; }
.dev-card__id { min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.dev-card__name { margin: 0; font-weight: 700; color: var(--ig-ink-900); }
.dev-card__bio { margin: 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.6; min-height: 42px; }
.dev-card__tags { display: flex; flex-wrap: wrap; gap: 6px; }
.dev-card__foot { display: flex; align-items: center; justify-content: space-between; margin-top: auto; padding-top: var(--ig-sp-2); font-size: var(--ig-fs-sm); }
.dev-card__score { display: inline-flex; align-items: center; gap: 4px; font-weight: 700; color: var(--ig-accent-deep); }

@media (max-width: 1199.98px) {
  .hero__inner { grid-template-columns: 1fr; }
  .hero__visual { display: none; }
}
@media (max-width: 767.98px) {
  .hero { padding: var(--ig-sp-6) var(--ig-sp-4); }
}
</style>
