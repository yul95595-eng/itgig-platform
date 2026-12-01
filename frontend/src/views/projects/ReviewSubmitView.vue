<template>
  <div class="ig-page review">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">提交合作评价</h1>
      <p class="ig-page-head__sub">真实客观的多维评分，将沉淀到对方主页，影响后续接单与发包。</p>
    </div>

    <ListSkeleton v-if="loading" :rows="4" />

    <template v-else-if="p">
      <el-alert
        v-if="!canReviewAny"
        type="info"
        :closable="false"
        show-icon
        title="当前项目不可评价"
        description="仅项目完成结算后、且该方向尚未评价时才能提交。若已评价过（每方向限一次），可返回工作台查看评价内容。"
      >
        <el-button link type="primary" @click="router.push(`/projects/${projectId}`)">返回项目工作台</el-button>
      </el-alert>

      <div v-else class="review__grid">
        <el-card class="ig-card review__form-card" shadow="never">
          <template #header>
            <div class="ig-flex-between">
              <span class="ig-section-title" style="margin: 0">
                {{ isToDeveloper ? '评价开发者' : '评价客户' }}
                <span class="review__peer">{{ peer?.nickname }}</span>
              </span>
              <StatusTag :label="p.statusLabel" size="large" dot />
            </div>
          </template>

          <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
            <el-form-item label="综合评分" prop="score">
              <div class="rate-line">
                <el-rate v-model="form.score" :size="32" allow-hover />
                <span class="rate-line__text">{{ scoreLabel }}</span>
              </div>
            </el-form-item>

            <div class="dim-grid">
              <el-form-item>
                <template #label>
                  <span class="dim-label">交付质量 <em>（选填）</em></span>
                </template>
                <el-rate v-model="form.qualityScore" allow-half class="rate-line--sm" />
              </el-form-item>
              <el-form-item>
                <template #label>
                  <span class="dim-label">响应速度 <em>（选填）</em></span>
                </template>
                <el-rate v-model="form.speedScore" allow-half class="rate-line--sm" />
              </el-form-item>
              <el-form-item>
                <template #label>
                  <span class="dim-label">沟通服务 <em>（选填）</em></span>
                </template>
                <el-rate v-model="form.serviceScore" allow-half class="rate-line--sm" />
              </el-form-item>
            </div>

            <el-form-item>
              <template #label>
                <span class="dim-label">评价标签 <em>（可多选，可自定义）</em></span>
              </template>
              <el-select
                v-model="form.tags"
                multiple filterable allow-create default-first-option collapse-tags collapse-tags-tooltip
                placeholder="选择或输入标签" class="review__tags"
              >
                <el-option v-for="t in tagOptions" :key="t" :label="t" :value="t" />
              </el-select>
            </el-form-item>

            <el-form-item label="详细评价" prop="comment">
              <el-input
                v-model="form.comment" type="textarea" :rows="5" maxlength="500" show-word-limit
                :placeholder="isToDeveloper
                  ? '例如：交付物结构清晰，按约定时间完成，接口文档完整，沟通响应快，值得推荐。'
                  : '例如：需求描述清晰稳定，验收反馈及时，付款爽快，是 Very 值得长期合作的客户。'"
              />
            </el-form-item>

            <div class="review__actions">
              <el-button type="primary" size="large" :loading="submitting" @click="submit">
                <el-icon><Star /></el-icon>&nbsp;提交评价
              </el-button>
              <el-button size="large" @click="router.push(`/projects/${projectId}`)">返回工作台</el-button>
            </div>
            <p class="review__tip">每个方向仅可评价一次；重复提交将被平台拦截。</p>
          </el-form>
        </el-card>

        <aside class="review__side">
          <div class="ig-card review__side-card">
            <div class="review__side-title">项目信息</div>
            <p class="review__side-project">{{ p.title }}</p>
            <div class="review__side-rows">
              <div><span>项目编号</span><b class="mono">{{ p.projectNo }}</b></div>
              <div><span>成交价（点）</span><b class="ig-money ig-money--accent">{{ formatPoints(p.agreedPrice) }}</b></div>
              <div><span>完成时间</span><b>{{ p.completedAt ? formatDateTime(p.completedAt) : '—' }}</b></div>
              <div><span>交付轮次</span><b>{{ p.deliverableRound }} 轮</b></div>
            </div>
            <el-divider style="margin: 16px 0" />
            <UserCell v-if="peer" :user="peer" size="large" />
          </div>

          <div class="ig-card review__side-card" v-if="existingReview">
            <div class="review__side-title">本次协作已有评价记录</div>
            <ScoreStars :value="existingReview.score" :size="14" />
            <p class="review__existing-comment">{{ existingReview.comment || '（未填写文字评价）' }}</p>
          </div>

          <div class="ig-card review__side-card review__guide">
            <div class="review__side-title">评价规则</div>
            <ul>
              <li>综合评分为必填，1–5 星</li>
              <li>质量 / 速度 / 服务三个维度为选填，支持半星</li>
              <li>评价一经提交不可修改，请谨慎打分</li>
              <li>平均分与五星数将计入对方信誉与成长值</li>
            </ul>
          </div>
        </aside>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { getProject } from '@/api/projects'
import { submitReview } from '@/api/reviews'
import { formatDateTime, formatPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import ScoreStars from '@/components/common/ScoreStars.vue'
import UserCell from '@/components/common/UserCell.vue'
import type { ProjectView, ReviewView } from '@/types'

const route = useRoute()
const router = useRouter()
const projectId = computed(() => Number(route.params.id))

const p = ref<ProjectView | null>(null)
const loading = ref(true)
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  score: 0,
  qualityScore: 0,
  speedScore: 0,
  serviceScore: 0,
  tags: [] as string[],
  comment: '',
})

const DEV_TAGS = ['交付及时', '质量过硬', '沟通顺畅', '专业能力强', '态度认真', '文档规范', '性价比高', '可长期合作']
const CLIENT_TAGS = ['需求清晰', '反馈及时', '决策果断', '配合度高', '付款爽快', '尊重专业', '验收合理']

/** 评价方向完全由后端 actions 布尔决定，前端不推断状态 */
const isToDeveloper = computed(() => !!p.value?.actions.canReviewDeveloper)
const canReviewAny = computed(() => !!p.value && (p.value.actions.canReviewDeveloper || p.value.actions.canReviewClient))
const peer = computed(() => {
  if (!p.value) return null
  return isToDeveloper.value ? p.value.developer : p.value.client
})
const tagOptions = computed(() => (isToDeveloper.value ? DEV_TAGS : CLIENT_TAGS))
const existingReview = computed<ReviewView | null>(() => {
  if (!p.value) return null
  return isToDeveloper.value ? p.value.reviewDeveloper : p.value.reviewClient
})

const SCORE_TEXT: Record<number, string> = {
  1: '很差', 2: '不满意', 3: '一般', 4: '满意', 5: '非常满意',
}
const scoreLabel = computed(() => SCORE_TEXT[form.score] ?? '请点击星星打分')

const rules: FormRules = {
  score: [{
    validator: (_r, v: number, cb) => (v >= 1 ? cb() : cb(new Error('请先给出 1–5 星的综合评分'))),
    trigger: 'change',
  }],
}

async function load() {
  loading.value = true
  try {
    p.value = await getProject(projectId.value)
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

async function submit() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok || !p.value) return
  submitting.value = true
  try {
    await submitReview(p.value.id, {
      score: form.score,
      qualityScore: form.qualityScore > 0 ? form.qualityScore : undefined,
      speedScore: form.speedScore > 0 ? form.speedScore : undefined,
      serviceScore: form.serviceScore > 0 ? form.serviceScore : undefined,
      tags: form.tags.length ? form.tags : undefined,
      comment: form.comment.trim() || undefined,
    })
    ElMessage.success('评价已提交，感谢你的真实反馈')
    router.push(`/projects/${p.value.id}`)
  } catch {
    /* 拦截器已提示（5005 重复评价 / 5001 状态机错误均在此路径） */
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.review__grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: var(--ig-sp-5);
  align-items: start;
}
.review__form-card :deep(.el-card__header) {
  padding: 18px 24px;
  border-bottom: 1px solid var(--ig-ink-100);
}
.review__peer {
  margin-left: 8px;
  color: var(--ig-jade-600);
  font-weight: 600;
}
.rate-line {
  display: flex;
  align-items: center;
  gap: 14px;
}
.rate-line__text {
  color: var(--ig-ink-500);
  font-size: var(--ig-fs-sm);
}
.dim-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0 16px;
}
.dim-label em {
  font-style: normal;
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-xs);
}
.review__tags {
  width: 100%;
}
.review__actions {
  display: flex;
  gap: 12px;
  margin-top: 4px;
}
.review__tip {
  margin: 12px 0 0;
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-xs);
}
.review__side {
  display: flex;
  flex-direction: column;
  gap: var(--ig-sp-4);
  position: sticky;
  top: calc(var(--ig-header-h) + 16px);
}
.review__side-card {
  padding: 20px 22px;
}
.review__side-title {
  font-weight: 700;
  margin-bottom: 12px;
}
.review__side-project {
  margin: 0 0 14px;
  font-size: var(--ig-fs-md);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.review__side-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: var(--ig-fs-sm);
}
.review__side-rows > div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}
.review__side-rows span {
  color: var(--ig-ink-400);
}
.mono {
  font-family: 'JetBrains Mono', 'Consolas', monospace;
  font-size: 12px;
}
.review__existing-comment {
  margin: 10px 0 0;
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-500);
}
.review__guide ul {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-500);
  line-height: 1.6;
}
@media (max-width: 1199.98px) {
  .review__grid {
    grid-template-columns: 1fr;
  }
  .review__side {
    position: static;
  }
}
@media (max-width: 767.98px) {
  .dim-grid {
    grid-template-columns: 1fr;
  }
}
</style>
