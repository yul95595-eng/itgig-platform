<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Check, Refresh, Setting } from '@element-plus/icons-vue'
import { getSettings, updateSettings } from '@/api/admin'
import { formatPercent, formatPoints } from '@/utils/format'
import { usePointStore } from '@/stores/point'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import FileUpload from '@/components/common/FileUpload.vue'

const loading = ref(true)
const failed = ref(false)
const saving = ref(false)
const point = usePointStore()

const form = reactive({
  platformFeeRate: 0.1,
  autoReview: false,
  withdrawMinAmount: 0,
  withdrawFeeRate: 0.01,
  /** §5.2 交付后自动验收放款天数，0 = 关闭（AMENDMENT v2.2 起可写） */
  escrowAutoAcceptDays: 7,
  /* ---- 资源点体系（SPEC §11.5）---- */
  exchangeRate: 0,
  rechargeMin: 0,
  /** 逗号分隔的快捷充值档位 */
  rechargeOptions: '',
  wechatQrUrl: '',
  sandboxAutoConfirm: false,
})

/* 参数生效范围提示：写参数只影响其后的新业务，历史快照不回溯 */
const scopeNotes = [
  {
    name: '平台服务费率',
    note: '在「选标成交 → 客户托管付款」时按当时费率计算开发者收入与平台抽成，已成交项目的分成比例不会因改率而变化。',
  },
  {
    name: '交付后自动验收天数',
    note: '由后端定时任务每日扫描执行；设为 0 即关闭自动放款，交付物将一直等待客户人工验收。',
  },
  {
    name: '兑换汇率与充值档位',
    note: '仅影响其后新建的充值订单应付金额，已存在的待支付订单沿用下单时的汇率快照。',
  },
  {
    name: '沙箱自助确认到账',
    note: '关闭后用户自助确认将被拒绝（错误码 5008），须在「充值订单」页人工审核放款。',
  },
]

/* 收款码上传：复用 FileUpload（string[]），单图取最新一张 */
const qrFiles = ref<string[]>([])

function onQrChange(v: string[]) {
  const last = v.length ? v[v.length - 1] : ''
  form.wechatQrUrl = last
  qrFiles.value = last ? [last] : []
}

const parsedOptions = computed(() =>
  form.rechargeOptions
    .split(/[,，\s]+/)
    .map((s) => s.trim())
    .filter(Boolean),
)

const perPointCny = computed(() =>
  form.exchangeRate > 0 ? (1 / form.exchangeRate).toFixed(2) : '—',
)

function apply(s: Awaited<ReturnType<typeof getSettings>>) {
  form.platformFeeRate = s.platformFeeRate
  form.autoReview = s.autoReview
  form.withdrawMinAmount = s.withdrawMinAmount
  form.withdrawFeeRate = s.withdrawFeeRate
  form.escrowAutoAcceptDays = s.escrowAutoAcceptDays ?? 0
  form.exchangeRate = s.exchangeRate
  form.rechargeMin = s.rechargeMin
  form.rechargeOptions = s.rechargeOptions
  form.wechatQrUrl = s.wechatQrUrl
  form.sandboxAutoConfirm = s.sandboxAutoConfirm
  qrFiles.value = s.wechatQrUrl ? [s.wechatQrUrl] : []
}

async function load() {
  loading.value = true
  failed.value = false
  try {
    apply(await getSettings())
  } catch {
    /* 拦截器已提示 */
    failed.value = true
  } finally {
    loading.value = false
  }
}

/** 档位串归一化为「正整数,正整数,…」；非法返回 null */
function normalizeOptions(): string | null {
  const parts = parsedOptions.value
  if (!parts.length) return ''
  const nums: number[] = []
  for (const p of parts) {
    const n = Number(p)
    if (!Number.isFinite(n) || !Number.isInteger(n) || n <= 0) return null
    nums.push(n)
  }
  return nums.join(',')
}

async function save() {
  const options = normalizeOptions()
  if (options === null) {
    ElMessage.warning('快捷充值档位必须是以英文逗号分隔的正整数点数，例如：100,300,500')
    return
  }
  try {
    await ElMessageBox.confirm(
      `将保存：服务费率 ${formatPercent(form.platformFeeRate)}、提现手续费率 ${formatPercent(form.withdrawFeeRate)}、` +
        `最低提现 ${formatPoints(form.withdrawMinAmount)}、自动验收天数 ${
          form.escrowAutoAcceptDays > 0 ? `${form.escrowAutoAcceptDays} 天` : '关闭'
        }；` +
        `汇率 1 元 = ${form.exchangeRate} 资源点、` +
        `单笔最低充值 ${formatPoints(form.rechargeMin)}、快捷档位${options ? ` ${options} 点` : '（无）'}、` +
        `沙箱自助确认${form.sandboxAutoConfirm ? '开启' : '关闭'}。新参数立即对后续业务生效，不影响历史订单。确认保存？`,
      '保存平台参数',
      { type: 'warning', confirmButtonText: '确认保存', cancelButtonText: '再想想' },
    )
  } catch {
    return /* 用户取消 */
  }
  saving.value = true
  try {
    const s = await updateSettings({
      platformFeeRate: form.platformFeeRate,
      autoReview: form.autoReview,
      withdrawMinAmount: form.withdrawMinAmount,
      withdrawFeeRate: form.withdrawFeeRate,
      escrowAutoAcceptDays: form.escrowAutoAcceptDays,
      exchangeRate: form.exchangeRate,
      rechargeMin: form.rechargeMin,
      rechargeOptions: options,
      wechatQrUrl: form.wechatQrUrl,
      sandboxAutoConfirm: form.sandboxAutoConfirm,
    })
    apply(s)
    /* 汇率可能已变化：刷新当前管理员会话的换算缓存 */
    await point.load(true)
    ElMessage.success('平台参数已更新')
  } catch {
    /* 拦截器已提示 */
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="ps">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">平台参数配置</h1>
        <p class="ig-page-head__sub">费率、资源点汇率与充值策略等全局业务参数</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">重新加载</el-button>
    </header>

    <ListSkeleton v-if="loading" :rows="6" />

    <EmptyState v-else-if="failed" text="平台参数读取失败" hint="请检查后端服务状态后重试。" icon="Setting">
      <template #action>
        <el-button type="primary" plain @click="load">重新加载</el-button>
      </template>
    </EmptyState>

    <div v-else class="ps__body">
      <div class="ig-card ps__form">
        <h3 class="ig-section-title">交易与结算参数</h3>

        <el-form label-position="top" @submit.prevent>
          <el-form-item>
            <template #label>
              <span class="ps__label">平台服务费率</span>
              <span class="ps__hint">当前生效 {{ formatPercent(form.platformFeeRate) }}，成交托管时从成交价（点）中计提</span>
            </template>
            <el-input-number
              v-model="form.platformFeeRate"
              :min="0"
              :max="0.5"
              :step="0.005"
              :precision="4"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">{{ formatPercent(form.platformFeeRate) }}</span>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">提现手续费率</span>
              <span class="ps__hint">后端允许区间 0 – 20%，出金时从申请点数中扣除</span>
            </template>
            <el-input-number
              v-model="form.withdrawFeeRate"
              :min="0"
              :max="0.2"
              :step="0.005"
              :precision="4"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">{{ formatPercent(form.withdrawFeeRate) }}</span>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">最低提现点数（资源点）</span>
              <span class="ps__hint">低于该点数的提现申请将被后端拒绝</span>
            </template>
            <el-input-number
              v-model="form.withdrawMinAmount"
              :min="1"
              :step="100"
              :precision="0"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">{{ formatPoints(form.withdrawMinAmount) }}</span>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">需求发布免审</span>
              <span class="ps__hint">开启后新发布需求跳过人工审核直接上架招募</span>
            </template>
            <el-switch v-model="form.autoReview" active-text="免审直接上架" inactive-text="需管理员审核" inline-prompt />
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">交付后自动验收天数</span>
              <span class="ps__hint">
                客户托管付款后，交付超过该天数仍未验收即由系统自动验收放款（SPEC §5.2）；填 0 表示关闭
              </span>
            </template>
            <el-input-number
              v-model="form.escrowAutoAcceptDays"
              :min="0"
              :max="365"
              :step="1"
              :precision="0"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">{{ form.escrowAutoAcceptDays > 0 ? `${form.escrowAutoAcceptDays} 天` : '已关闭' }}</span>
          </el-form-item>

          <h3 class="ig-section-title ps__group">资源点汇率与充值</h3>

          <el-form-item>
            <template #label>
              <span class="ps__label">兑换汇率（1 元 = N 资源点）</span>
              <span class="ps__hint">充值按该汇率折算人民币应付金额；当前 1 点 ≈ ¥{{ perPointCny }}</span>
            </template>
            <el-input-number
              v-model="form.exchangeRate"
              :min="0.01"
              :step="1"
              :precision="2"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">1 元 = {{ form.exchangeRate }} 点</span>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">单笔最低充值点数（资源点）</span>
              <span class="ps__hint">低于该点数的充值订单会被后端拒绝（错误码 5007）</span>
            </template>
            <el-input-number
              v-model="form.rechargeMin"
              :min="1"
              :step="100"
              :precision="0"
              controls-position="right"
              style="width: 200px"
            />
            <span class="ps__equiv">{{ formatPoints(form.rechargeMin) }}</span>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">快捷充值档位（点数，英文逗号分隔）</span>
              <span class="ps__hint">保存后展示为充值面板的快捷按钮；留空则仅支持自定义点数</span>
            </template>
            <el-input
              v-model="form.rechargeOptions"
              placeholder="例如：100,300,500,1000"
              clearable
              style="width: 320px"
            />
            <div v-if="parsedOptions.length" class="ps__chips">
              <el-tag v-for="o in parsedOptions" :key="o" size="small" type="info" effect="plain">{{ o }} 点</el-tag>
            </div>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">微信收款码图片</span>
              <span class="ps__hint">上传后在用户充值面板展示；未上传时面板显示占位提示</span>
            </template>
            <div class="ps__qr">
              <FileUpload
                :model-value="qrFiles"
                :multiple="false"
                tip="上传 PNG / JPG 收款码图片，单个不超过 10MB"
                @update:model-value="onQrChange"
              />
              <div class="ps__qr-preview">
                <img v-if="form.wechatQrUrl" :src="form.wechatQrUrl" alt="微信收款码预览" />
                <p v-else class="ps__qr-empty">尚未上传收款码，用户充值面板将显示占位提示</p>
              </div>
            </div>
          </el-form-item>

          <el-form-item>
            <template #label>
              <span class="ps__label">沙箱自助确认到账</span>
              <span class="ps__hint">
                开启：毕业设计沙箱演示，用户可自行确认到账（模拟行为，不产生真实资金流转）；
                关闭：充值订单需管理员在「充值订单」页人工审核，用户自助确认将被拒绝（错误码 5008）
              </span>
            </template>
            <el-switch v-model="form.sandboxAutoConfirm" active-text="沙箱自助确认" inactive-text="管理员人工审核" inline-prompt />
          </el-form-item>

          <div class="ps__actions">
            <el-button type="primary" :icon="Check" :loading="saving" @click="save">保存配置</el-button>
            <el-button plain :disabled="saving" @click="load">放弃修改并重载</el-button>
          </div>
        </el-form>
      </div>

      <div class="ig-card ps__readonly">
        <h3 class="ig-section-title">参数生效范围</h3>
        <p class="ig-page-head__sub">所有参数保存后立即生效，且只作用于其后的新业务</p>
        <ul class="ps__notes">
          <li v-for="n in scopeNotes" :key="n.name">
            <span class="ps__notes-name">{{ n.name }}</span>
            <span class="ps__notes-body">{{ n.note }}</span>
          </li>
        </ul>
        <el-alert
          type="warning"
          :closable="false"
          show-icon
          class="ps__alert"
          title="自动验收放款与人工验收在资金上完全等价（同一结算实现），平台不会因此额外收费；客户若有异议可在结算前发起纠纷仲裁。"
        />
      </div>
    </div>
  </section>
</template>

<style scoped>
.ps__body {
  display: grid;
  grid-template-columns: minmax(0, 640px) minmax(0, 1fr);
  gap: var(--ig-sp-4);
  align-items: start;
}
.ps__form,
.ps__readonly {
  padding: var(--ig-sp-4) var(--ig-sp-5);
}
.ps__label {
  font-weight: 600;
  color: var(--ig-ink-900);
  margin-right: var(--ig-sp-2);
}
.ps__hint {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.ps__equiv {
  margin-left: var(--ig-sp-3);
  font-family: var(--ig-font-mono);
  font-size: var(--ig-fs-sm);
  color: var(--ig-jade-700, #16876F);
}
.ps__group {
  margin-top: var(--ig-sp-2);
  padding-top: var(--ig-sp-4);
  border-top: 1px dashed var(--ig-ink-200);
}
.ps__chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--ig-sp-2);
  margin-top: var(--ig-sp-2);
}
.ps__qr {
  width: 100%;
}
.ps__qr-preview {
  margin-top: var(--ig-sp-3);
}
.ps__qr-preview img {
  display: block;
  width: 160px;
  height: 160px;
  object-fit: contain;
  border: 1px solid var(--ig-ink-200);
  border-radius: var(--ig-radius);
  background: var(--ig-card-alt, #F6F8F7);
  padding: var(--ig-sp-2);
}
.ps__qr-empty {
  margin: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.ps__actions {
  display: flex;
  gap: var(--ig-sp-2);
  margin-top: var(--ig-sp-2);
}
.ps__readonly {
  max-width: 420px;
}
.ps__notes {
  margin: var(--ig-sp-3) 0 0;
  padding: 0;
  list-style: none;
  display: grid;
  gap: var(--ig-sp-3);
}
.ps__notes li {
  padding-left: var(--ig-sp-3);
  border-left: 2px solid var(--ig-jade-700, #16876f);
}
.ps__notes-name {
  display: block;
  font-weight: 600;
  color: var(--ig-ink-900);
}
.ps__notes-body {
  font-size: var(--ig-fs-xs);
  line-height: 1.7;
  color: var(--ig-ink-400);
}
.ps__alert {
  margin-top: var(--ig-sp-3);
  border-radius: var(--ig-radius);
}
@media (max-width: 1023px) {
  .ps__body {
    grid-template-columns: minmax(0, 1fr);
  }
  .ps__readonly {
    max-width: none;
  }
}
</style>
