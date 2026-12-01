<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getUser, listDevelopers } from '@/api/users'
import { listUserReviews } from '@/api/reviews'
import { formatPoints, avatarText, num } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import EmptyState from '@/components/common/EmptyState.vue'
import LevelBadge from '@/components/common/LevelBadge.vue'
import Pagination from '@/components/common/Pagination.vue'
import ScoreStars from '@/components/common/ScoreStars.vue'
import TimeText from '@/components/common/TimeText.vue'
import type { ReviewDirection, ReviewView, UserView } from '@/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const userId = computed(() => Number(route.params.id))
const user = ref<UserView | null>(null)
const loading = ref(true)
const notFound = ref(false)

const reviews = ref<ReviewView[]>([])
const reviewsLoading = ref(false)
const reviewDirection = ref<ReviewDirection | ''>('')
const rPage = ref(0)
const rSize = ref(5)
const rTotal = ref(0)

/** 相似开发者推荐 */
const similar = ref<UserView[]>([])

async function loadUser() {
  loading.value = true
  notFound.value = false
  try {
    user.value = await getUser(userId.value)
    void loadSimilar()
  } catch {
    notFound.value = true
  } finally {
    loading.value = false
  }
}

async function loadSimilar() {
  try {
    const res = await listDevelopers({ sort: 'rating', page: 0, size: 6 })
    similar.value = res.content.filter((d) => d.id !== userId.value).slice(0, 4)
  } catch {
    similar.value = []
  }
}

async function loadReviews() {
  reviewsLoading.value = true
  try {
    const res = await listUserReviews(userId.value, {
      direction: reviewDirection.value || undefined,
      page: rPage.value,
      size: rSize.value,
    })
    reviews.value = res.content
    rTotal.value = res.totalElements
  } catch {
    /* ignore */
  } finally {
    reviewsLoading.value = false
  }
}

watch(reviewDirection, () => {
  rPage.value = 0
  void loadReviews()
})

watch(userId, (v) => {
  if (v) {
    rPage.value = 0
    reviewDirection.value = ''
    void loadUser()
    void loadReviews()
  }
})

onMounted(() => {
  void loadUser()
  void loadReviews()
})

function avgOf(d: ReviewDirection): string {
  if (!user.value) return '—'
  const avg = d === 'CLIENT_TO_DEVELOPER' ? user.value.devRatingAvg : user.value.clientRatingAvg
  return avg ? num(avg).toFixed(1) : '—'
}
</script>

<template>
  <div class="ig-page dprofile">
    <el-skeleton v-if="loading" class="ig-card dprofile__skel" animated :rows="8" />

    <template v-else-if="user">
      <!-- 头部资料卡 -->
      <section class="ig-card dprofile__hero">
        <div class="dprofile__id">
          <span class="ig-avatar is-xl">
            <img v-if="user.avatarUrl" :src="user.avatarUrl" :alt="user.nickname" />
            <template v-else>{{ avatarText(user.nickname) }}</template>
          </span>
          <div class="dprofile__idmain">
            <div class="dprofile__name-line">
              <h1 class="dprofile__name">{{ user.nickname }}</h1>
              <LevelBadge :level="user.level" :name="user.levelName" />
              <span v-if="user.realnameStatus === 'VERIFIED'" class="dprofile__verified"><el-icon><CircleCheck /></el-icon>已实名</span>
            </div>
            <p class="dprofile__bio">{{ user.bio || '这位开发者还没有填写简介' }}</p>
            <div v-if="user.skills.length" class="dprofile__tags">
              <span v-for="t in user.skills" :key="t" class="ig-role-chip ig-role-chip--dev">{{ t }}</span>
            </div>
            <div class="dprofile__sub">
              <span v-if="user.city"><el-icon><Location /></el-icon>{{ user.city }}</span>
              <span v-if="user.yearsOfExperience"><el-icon><Briefcase /></el-icon>{{ user.yearsOfExperience }} 年经验</span>
              <span><el-icon><Clock /></el-icon>入驻于 {{ user.createdAt.slice(0, 10) }}</span>
            </div>
          </div>
        </div>
        <div class="dprofile__stats">
          <div class="dstat">
            <b>{{ avgOf('CLIENT_TO_DEVELOPER') }}</b>
            <span>接单评分 · {{ user.devRatingCount }} 评价</span>
          </div>
          <div class="dstat">
            <b>{{ user.completedProjects }}</b>
            <span>累计完单</span>
          </div>
          <div class="dstat">
            <b>{{ user.growthValue }}</b>
            <span>成长值</span>
          </div>
        </div>
        <div class="dprofile__ops">
          <el-button v-if="auth.isClient" type="primary" round @click="router.push('/requirements')">
            去需求大厅邀约
          </el-button>
          <el-button v-if="user.id === auth.userId" round @click="router.push('/profile')">管理我的资料</el-button>
        </div>
      </section>

      <div class="dprofile__grid">
        <main class="dprofile__main">
          <!-- 评价列表 -->
          <section class="ig-card dprofile__reviews">
            <div class="ig-flex-between">
              <h2 class="ig-section-title" style="margin: 0">评价记录（{{ rTotal }}）</h2>
              <el-radio-group v-model="reviewDirection" size="small">
                <el-radio-button value="">全部</el-radio-button>
                <el-radio-button value="CLIENT_TO_DEVELOPER">客户给他的评价</el-radio-button>
                <el-radio-button value="DEVELOPER_TO_CLIENT">他给客户的评价</el-radio-button>
              </el-radio-group>
            </div>

            <div v-if="reviewsLoading" style="margin-top: 16px"><el-skeleton animated :rows="6" /></div>

            <div v-else-if="reviews.length" class="rev__list">
              <article v-for="rv in reviews" :key="rv.id" class="rev">
                <div class="rev__head">
                  <span class="ig-avatar is-sm">
                    <img v-if="rv.fromUser.avatarUrl" :src="rv.fromUser.avatarUrl" :alt="rv.fromUser.nickname" />
                    <template v-else>{{ avatarText(rv.fromUser.nickname) }}</template>
                  </span>
                  <div class="rev__who">
                    <b>{{ rv.fromUser.nickname }}</b>
                    <span class="rev__dir">{{ rv.directionLabel }}</span>
                  </div>
                  <div class="rev__score">
                    <ScoreStars :value="rv.score" />
                    <TimeText :value="rv.createdAt" class="rev__time" />
                  </div>
                </div>
                <div v-if="rv.qualityScore || rv.speedScore || rv.serviceScore" class="rev__dims">
                  <span v-if="rv.qualityScore">质量 {{ rv.qualityScore }}</span>
                  <span v-if="rv.speedScore">速度 {{ rv.speedScore }}</span>
                  <span v-if="rv.serviceScore">服务 {{ rv.serviceScore }}</span>
                </div>
                <div v-if="rv.tags.length" class="rev__tags">
                  <span v-for="t in rv.tags" :key="t" class="ig-role-chip">{{ t }}</span>
                </div>
                <p v-if="rv.comment" class="rev__comment">{{ rv.comment }}</p>
                <p class="rev__proj"><el-icon><Suitcase /></el-icon>来自协作项目《{{ rv.projectTitle }}》</p>
              </article>
              <Pagination :page="rPage" :size="rSize" :total="rTotal" @update:page="(v) => { rPage = v; loadReviews() }" />
            </div>

            <EmptyState v-else text="暂无评价" hint="完成交付结算后，评价会展示在这里" icon="Star" />
          </section>
        </main>

        <aside class="dprofile__side">
          <div class="ig-card side__card">
            <p class="side__title">信誉概览</p>
            <div class="side__row"><span>接单评分</span><b>{{ avgOf('CLIENT_TO_DEVELOPER') }}</b></div>
            <div class="side__row"><span>被评价数</span><b>{{ user.devRatingCount }}</b></div>
            <div class="side__row"><span>作为客户评分</span><b>{{ avgOf('DEVELOPER_TO_CLIENT') }}</b></div>
            <div class="side__row"><span>累计收入（点）</span><b class="ig-money ig-money--in">{{ user.totalEarned > 0 ? formatPoints(user.totalEarned) : '—' }}</b></div>
            <div class="side__row"><span>资料完整度</span><b>{{ user.profileCompleteness }}%</b></div>
          </div>

          <div v-if="similar.length" class="ig-card side__card">
            <p class="side__title">相似口碑开发者</p>
            <div class="side__sim">
              <div
                v-for="d in similar"
                :key="d.id"
                class="side__sim-item"
                @click="router.push(`/developers/${d.id}`)"
              >
                <span class="ig-avatar is-sm">
                  <img v-if="d.avatarUrl" :src="d.avatarUrl" :alt="d.nickname" />
                  <template v-else>{{ avatarText(d.nickname) }}</template>
                </span>
                <div class="side__sim-main">
                  <b class="ig-ellipsis">{{ d.nickname }}</b>
                  <ScoreStars :value="d.devRatingAvg ?? 0" :count="d.devRatingCount" :size="12" />
                </div>
              </div>
            </div>
          </div>
        </aside>
      </div>
    </template>

    <EmptyState v-else text="用户不存在" icon="Avatar">
      <template #action>
        <el-button round @click="router.push('/developers')">返回开发者市场</el-button>
      </template>
    </EmptyState>
  </div>
</template>

<style scoped>
.dprofile__skel { padding: var(--ig-sp-5); }
.dprofile__hero { padding: var(--ig-sp-5); display: flex; flex-direction: column; gap: var(--ig-sp-4); margin-bottom: var(--ig-sp-4); }
.dprofile__id { display: flex; gap: var(--ig-sp-4); min-width: 0; }
.dprofile__idmain { flex: 1; min-width: 0; }
.dprofile__name-line { display: flex; align-items: center; gap: var(--ig-sp-3); flex-wrap: wrap; }
.dprofile__name { margin: 0; font-size: var(--ig-fs-xl); font-weight: 800; color: var(--ig-ink-900); }
.dprofile__verified { display: inline-flex; align-items: center; gap: 4px; font-size: var(--ig-fs-xs); color: var(--ig-success-500, #2F9E63); font-weight: 600; }
.dprofile__bio { margin: var(--ig-sp-2) 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 1.7; }
.dprofile__tags { display: flex; flex-wrap: wrap; gap: 6px; }
.dprofile__sub { display: flex; gap: var(--ig-sp-4); margin-top: var(--ig-sp-3); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); flex-wrap: wrap; }
.dprofile__sub span { display: inline-flex; align-items: center; gap: 4px; }
.dprofile__stats { display: flex; gap: var(--ig-sp-8); padding: var(--ig-sp-4) 0 0; border-top: 1px dashed var(--ig-ink-100); flex-wrap: wrap; }
.dstat { display: flex; flex-direction: column; }
.dstat b { font-size: var(--ig-fs-xl); font-weight: 800; color: var(--ig-jade-600); }
.dstat span { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); margin-top: 2px; }
.dprofile__ops { display: flex; gap: var(--ig-sp-2); }

.dprofile__grid { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: var(--ig-sp-4); align-items: start; }
.dprofile__reviews { padding: var(--ig-sp-5); }
.rev__list { margin-top: var(--ig-sp-4); display: flex; flex-direction: column; gap: var(--ig-sp-2); }
.rev { padding: var(--ig-sp-4) 0; border-bottom: 1px solid var(--ig-ink-100); }
.rev:last-child { border-bottom: none; }
.rev__head { display: flex; align-items: center; gap: var(--ig-sp-3); }
.rev__who { display: flex; flex-direction: column; min-width: 0; }
.rev__who b { font-size: var(--ig-fs-sm); color: var(--ig-ink-800); }
.rev__dir { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.rev__score { margin-left: auto; display: flex; align-items: center; gap: var(--ig-sp-3); }
.rev__time { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }
.rev__dims { display: flex; gap: var(--ig-sp-3); margin-top: var(--ig-sp-2); font-size: var(--ig-fs-xs); color: var(--ig-ink-500); }
.rev__dims span { background: var(--ig-card-alt); border-radius: var(--ig-radius-sm); padding: 2px 8px; }
.rev__tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: var(--ig-sp-2); }
.rev__comment { margin: var(--ig-sp-2) 0 0; font-size: var(--ig-fs-sm); color: var(--ig-ink-600); line-height: 1.7; }
.rev__proj { display: inline-flex; align-items: center; gap: 4px; margin: 6px 0 0; font-size: var(--ig-fs-xs); color: var(--ig-ink-400); }

.dprofile__side { display: flex; flex-direction: column; gap: var(--ig-sp-4); }
.side__card { padding: var(--ig-sp-4); }
.side__title { margin: 0 0 var(--ig-sp-3); font-weight: 700; font-size: var(--ig-fs-sm); color: var(--ig-ink-800); }
.side__row { display: flex; justify-content: space-between; font-size: var(--ig-fs-sm); padding: 6px 0; color: var(--ig-ink-500); }
.side__row b { color: var(--ig-ink-800); font-weight: 600; }
.side__sim { display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.side__sim-item { display: flex; align-items: center; gap: var(--ig-sp-3); cursor: pointer; border-radius: var(--ig-radius); padding: 4px; }
.side__sim-item:hover { background: var(--ig-jade-50); }
.side__sim-main { min-width: 0; flex: 1; }
.side__sim-main b { display: block; font-size: var(--ig-fs-sm); color: var(--ig-ink-800); }

@media (max-width: 1199.98px) {
  .dprofile__grid { grid-template-columns: 1fr; }
  .dprofile__side { flex-direction: row; flex-wrap: wrap; }
  .dprofile__side > * { flex: 1 1 260px; }
}
@media (max-width: 767.98px) {
  .dprofile__id { flex-direction: column; }
  .dprofile__stats { gap: var(--ig-sp-5); }
}
</style>
