<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { getRequirement, publishRequirement, updateRequirement } from '@/api/requirements'
import { CATEGORY_OPTIONS } from '@/utils/labels'
import { usePointStore } from '@/stores/point'
import type { PublishRequirementRequest, RequirementCategory } from '@/types'

const route = useRoute()
const router = useRouter()
const point = usePointStore()

const editId = computed(() => (route.params.id ? Number(route.params.id) : null))
const isEdit = computed(() => editId.value !== null)

const formRef = ref<FormInstance>()
const submitting = ref(false)
const loading = ref(false)

const form = reactive({
  title: '',
  description: '',
  category: 'WEB' as RequirementCategory,
  skillTags: [] as string[],
  budgetMin: undefined as number | undefined,
  budgetMax: undefined as number | undefined,
  expectedDays: undefined as number | undefined,
  deadline: '' as string,
})

const SKILL_PRESETS = ['Vue', 'React', 'TypeScript', 'Java', 'Spring Boot', 'Python', 'Django', 'Go', 'Node.js', 'MySQL', 'Redis', '小程序', 'Flutter', 'Android', 'iOS', 'UI设计', 'Figma', '大数据', '机器学习', 'Docker', 'K8s', 'Nginx']

const rules: FormRules = {
  title: [
    { required: true, message: '请填写需求标题', trigger: 'blur' },
    { min: 8, max: 60, message: '标题 8–60 字，具体清晰更易获得投标', trigger: 'blur' },
  ],
  description: [
    { required: true, message: '请填写需求描述', trigger: 'blur' },
    { min: 20, message: '描述至少 20 字，请说明功能范围、技术栈与交付物', trigger: 'blur' },
  ],
  category: [{ required: true, message: '请选择需求分类', trigger: 'change' }],
  budgetMin: [
    { required: true, message: '请填写预算下限', trigger: 'blur' },
    { type: 'number', min: 100, message: '预算下限至少 100 点', trigger: 'blur' },
  ],
  budgetMax: [
    { required: true, message: '请填写预算上限', trigger: 'blur' },
    {
      validator: (_r, v: number, cb) => {
        if (v != null && form.budgetMin != null && v < form.budgetMin) cb(new Error('预算上限不能低于下限'))
        else cb()
      },
      trigger: 'blur',
    },
  ],
}

/** 预算折算人民币参考（SPEC §11.6：输入框下方实时提示 ≈ ¥x.00） */
const budgetCnyHint = computed(() => {
  const parts: string[] = []
  if (form.budgetMin && form.budgetMin > 0) parts.push(`下限 ≈ ${point.cnyText(form.budgetMin)}`)
  if (form.budgetMax && form.budgetMax > 0) parts.push(`上限 ≈ ${point.cnyText(form.budgetMax)}`)
  if (!parts.length) return ''
  return `${parts.join(' · ')}（1 元 = ${point.rate} ${point.unitLabel}，仅供预算参考）`
})

async function loadForEdit() {
  if (!editId.value) return
  loading.value = true
  try {
    const r = await getRequirement(editId.value)
    if (!r.canManage) {
      ElMessage.error('只能编辑自己发布的需求')
      router.replace(`/requirements/${r.id}`)
      return
    }
    form.title = r.title
    form.description = r.description
    form.category = r.category
    form.skillTags = [...r.skillTags]
    form.budgetMin = r.budgetMin
    form.budgetMax = r.budgetMax
    form.expectedDays = r.expectedDays ?? undefined
    form.deadline = r.deadline ?? ''
  } catch {
    router.replace('/requirements')
  } finally {
    loading.value = false
  }
}

async function submit() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  const payload: PublishRequirementRequest = {
    title: form.title.trim(),
    description: form.description.trim(),
    category: form.category,
    skillTags: form.skillTags.map((t) => t.trim()).filter(Boolean),
    budgetMin: form.budgetMin!,
    budgetMax: form.budgetMax!,
    expectedDays: form.expectedDays ?? null,
    deadline: form.deadline || null,
  }
  submitting.value = true
  try {
    const res = isEdit.value
      ? await updateRequirement(editId.value!, payload)
      : await publishRequirement(payload)
    ElMessage.success(isEdit.value ? '需求已更新，重新进入审核' : '需求已发布，平台审核通过后将在大厅展示')
    router.push(`/requirements/${res.id}`)
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

onMounted(loadForEdit)
</script>

<template>
  <div class="ig-page publish">
    <div class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">{{ isEdit ? '编辑需求' : '发布需求' }}</h1>
        <p class="ig-page-head__sub">描述清楚功能与交付标准，可显著提升投标质量与成交速度</p>
      </div>
    </div>

    <el-skeleton v-if="loading" class="ig-card publish__card" animated :rows="10" />

    <div v-else class="publish__grid">
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="ig-card publish__card"
        @submit.prevent
      >
        <el-form-item label="需求标题" prop="title">
          <el-input v-model="form.title" maxlength="60" show-word-limit placeholder="例如：企业内部 OA 系统前端重构（Vue3）" />
        </el-form-item>

        <el-form-item label="需求分类" prop="category">
          <el-radio-group v-model="form.category">
            <el-radio-button v-for="c in CATEGORY_OPTIONS" :key="c.value" :value="c.value">{{ c.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="需求描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="8"
            maxlength="3000"
            show-word-limit
            placeholder="请说明：项目背景 / 功能范围与核心页面 / 技术栈偏好 / 交付物与验收标准 / 维护预期"
          />
        </el-form-item>

        <el-form-item label="技能标签（可自建）">
          <el-select
            v-model="form.skillTags"
            multiple
            filterable
            allow-create
            default-first-option
            placeholder="选择或输入技术关键词，如 Vue / Spring Boot"
            style="width: 100%"
          >
            <el-option v-for="s in SKILL_PRESETS" :key="s" :label="s" :value="s" />
          </el-select>
        </el-form-item>

        <div class="publish__row2">
          <el-form-item label="预算下限（资源点）" prop="budgetMin">
            <el-input-number v-model="form.budgetMin" :min="100" :step="500" :precision="0" style="width: 100%" placeholder="如 50000" />
          </el-form-item>
          <el-form-item label="预算上限（资源点）" prop="budgetMax">
            <el-input-number v-model="form.budgetMax" :min="100" :step="500" :precision="0" style="width: 100%" placeholder="如 120000" />
          </el-form-item>
        </div>
        <p v-if="budgetCnyHint" class="publish__cny-hint">{{ budgetCnyHint }}</p>

        <div class="publish__row2">
          <el-form-item label="期望工期（天）">
            <el-input-number v-model="form.expectedDays" :min="1" :max="365" style="width: 100%" placeholder="留空表示面议" />
          </el-form-item>
          <el-form-item label="截止日期">
            <el-date-picker
              v-model="form.deadline"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="留空表示不限"
              style="width: 100%"
            />
          </el-form-item>
        </div>

        <div class="publish__foot">
          <el-button size="large" @click="router.back()">返回</el-button>
          <el-button type="primary" size="large" round :loading="submitting" @click="submit">
            {{ isEdit ? '保存修改' : '提交发布' }}
          </el-button>
        </div>
      </el-form>

      <aside class="publish__tips">
        <div class="ig-card publish__tip-card">
          <p class="publish__tip-title"><el-icon><InfoFilled /></el-icon>发布流程说明</p>
          <el-steps direction="vertical" :active="1" class="publish__steps">
            <el-step title="提交" description="填写完成后提交，进入平台审核" />
            <el-step title="平台审核" description="管理员核验合规性，未通过将驳回" />
            <el-step title="大厅招募" description="审核通过进入需求大厅，接受投标" />
            <el-step title="选标成交" description="从投标中择优，自动生成托管项目" />
          </el-steps>
        </div>
        <div class="ig-card publish__tip-card">
          <p class="publish__tip-title"><el-icon><Warning /></el-icon>填写建议</p>
          <ul class="publish__list">
            <li>标题写清「做什么 + 技术方向」</li>
            <li>预算以资源点计价，下方有人民币换算参考</li>
            <li>预算区间过窄会显著减少投标</li>
            <li>交付物明确到页面/接口/文档粒度</li>
            <li>涉及账号密码等敏感信息请勿写入描述</li>
          </ul>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.publish__grid { display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: var(--ig-sp-4); align-items: start; }
.publish__card { padding: var(--ig-sp-5); }
.publish__card :deep(.el-form-item__label) { font-weight: 600; color: var(--ig-ink-700); }
.publish__row2 { display: grid; grid-template-columns: 1fr 1fr; gap: 0 var(--ig-sp-4); }
.publish__cny-hint {
  margin: calc(-1 * var(--ig-sp-2)) 0 var(--ig-sp-4);
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.publish__foot { display: flex; justify-content: flex-end; gap: var(--ig-sp-3); margin-top: var(--ig-sp-2); }
.publish__tips { display: flex; flex-direction: column; gap: var(--ig-sp-4); }
.publish__tip-card { padding: var(--ig-sp-4); }
.publish__tip-title { margin: 0 0 var(--ig-sp-3); font-weight: 700; color: var(--ig-ink-800); display: flex; align-items: center; gap: 6px; font-size: var(--ig-fs-sm); }
.publish__steps { --el-text-color-primary: var(--ig-ink-800); }
.publish__list { margin: 0; padding-left: 18px; font-size: var(--ig-fs-sm); color: var(--ig-ink-500); line-height: 2; }
@media (max-width: 1199.98px) {
  .publish__grid { grid-template-columns: 1fr; }
  .publish__tips { flex-direction: row; flex-wrap: wrap; }
  .publish__tips > * { flex: 1 1 280px; }
}
@media (max-width: 767.98px) {
  .publish__row2 { grid-template-columns: 1fr; }
}
</style>
