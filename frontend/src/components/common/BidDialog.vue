<script setup lang="ts">
import { reactive, ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { BizError } from '@/api/http'
import { bid } from '@/api/proposals'
import { formatPointBudget } from '@/utils/format'
import { usePointStore } from '@/stores/point'
import type { CreateProposalRequest, RequirementView } from '@/types'

const props = defineProps<{
  modelValue: boolean
  requirement: RequirementView | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'submitted'): void
}>()

const router = useRouter()
const point = usePointStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)

const form = reactive<CreateProposalRequest>({
  price: 0,
  deliveryDays: 7,
  coverLetter: '',
  portfolioUrl: '',
})

const rules: FormRules = {
  price: [
    { required: true, message: '请输入报价点数', trigger: 'blur' },
    { type: 'number', min: 1, message: '报价必须大于 0 点', trigger: 'blur' },
  ],
  deliveryDays: [
    { required: true, message: '请输入交付天数', trigger: 'blur' },
    { type: 'number', min: 1, message: '至少 1 天', trigger: 'blur' },
  ],
  coverLetter: [
    { required: true, message: '请填写投标说明', trigger: 'blur' },
    { min: 10, message: '至少 10 个字，认真介绍你的方案', trigger: 'blur' },
  ],
}

const budgetHint = computed(() =>
  props.requirement ? `客户预算：${formatPointBudget(props.requirement.budgetMin, props.requirement.budgetMax)}` : '',
)

/** 报价折算参考：1 元 = rate 点（SPEC §11.2） */
const priceCnyHint = computed(() =>
  form.price > 0 ? `≈ ${point.cnyText(form.price)} · 按当前汇率 1 元 = ${point.rate} ${point.unitLabel}` : '',
)

function reset() {
  form.price = props.requirement?.budgetMin ?? 0
  form.deliveryDays = props.requirement?.expectedDays ?? 7
  form.coverLetter = ''
  form.portfolioUrl = ''
  formRef.value?.clearValidate()
}

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  if (!props.requirement) return
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  submitting.value = true
  try {
    await bid(props.requirement.id, {
      price: Number(form.price),
      deliveryDays: Number(form.deliveryDays),
      coverLetter: form.coverLetter.trim(),
      portfolioUrl: (form.portfolioUrl ?? '').trim() || undefined,
    })
    ElMessage.success('投标已提交，等待客户选标')
    emit('submitted')
    close()
  } catch (err) {
    if (err instanceof BizError && err.code === 2003) {
      try {
        await ElMessageBox.confirm(
          '投标前需完成实名认证，是否现在前往个人中心认证？',
          '需要实名认证',
          { type: 'warning', confirmButtonText: '去认证', cancelButtonText: '稍后再说' },
        )
        router.push('/profile')
      } catch { /* 取消 */ }
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="提交投标"
    width="560px"
    append-to-body
    @open="reset"
    @closed="emit('update:modelValue', false)"
  >
    <div v-if="requirement" class="bid-ctx">
      <p class="bid-ctx__title ig-ellipsis">{{ requirement.title }}</p>
      <p class="bid-ctx__hint">{{ budgetHint }}</p>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="报价金额（资源点）" prop="price">
        <el-input-number v-model="form.price" :min="1" :step="100" :precision="0" controls-position="right" style="width: 220px" />
        <p v-if="priceCnyHint" class="bid__cny-hint">{{ priceCnyHint }}</p>
      </el-form-item>
      <el-form-item label="预计交付天数" prop="deliveryDays">
        <el-input-number v-model="form.deliveryDays" :min="1" :max="365" controls-position="right" style="width: 220px" />
      </el-form-item>
      <el-form-item label="投标说明 / 方案" prop="coverLetter">
        <el-input v-model="form.coverLetter" type="textarea" :rows="4" maxlength="800" show-word-limit placeholder="介绍你的相关经验、技术方案与交付计划" />
      </el-form-item>
      <el-form-item label="作品集链接（选填）">
        <el-input v-model="form.portfolioUrl" placeholder="https:// 你的过往作品或案例链接" />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确认投标</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.bid-ctx {
  background: var(--ig-card-alt);
  border: 1px solid var(--ig-ink-100);
  border-radius: var(--ig-radius);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
}
.bid-ctx__title { font-weight: 650; color: var(--ig-ink-900); }
.bid-ctx__hint { font-size: var(--ig-fs-sm); color: var(--ig-ink-500); margin-top: 2px; }
.bid__cny-hint {
  margin: 6px 0 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
</style>
