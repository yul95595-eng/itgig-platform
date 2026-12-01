<template>
  <div class="ig-page wallet">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">我的钱包</h1>
      <p class="ig-page-head__sub">
        平台计价单位为「{{ point.unitLabel }}」；余额、托管冻结与全部点数流水都在这里，人民币金额仅作换算参考。交易走担保托管，验收结算后自动入账。
      </p>
    </div>

    <!-- 1. 资产卡 -->
    <div class="wallet__hero ig-card" v-loading="loadingWallet">
      <div class="hero__main">
        <div class="hero__label">可用余额（{{ w?.unitLabel || point.unitLabel }}）</div>
        <div class="hero__balance">{{ formatPoints(w?.balance) }}</div>
        <div class="hero__cny" v-if="w">
          ≈ {{ formatMoney(w.balanceCny) }} 参考值 · 当前汇率 1 元 = {{ point.rate }} {{ point.unitLabel }}
        </div>
        <div class="hero__sub-rows">
          <span>可换回 <b>{{ formatPoints(w?.withdrawableAmount) }}</b></span>
          <span class="hero__divider" />
          <span>
            托管 / 冻结 <b>{{ formatPoints(w?.frozenAmount) }}</b>
            <em v-if="w" class="hero__inline-cny">≈ {{ formatMoney(w.frozenCny) }}</em>
          </span>
        </div>
        <div class="hero__actions">
          <el-button type="primary" round @click="scrollToBlock('recharge')">
            <el-icon><Wallet /></el-icon>&nbsp;充值点数
          </el-button>
          <el-button round plain type="primary" @click="scrollToBlock('withdraw')">
            <el-icon><Money /></el-icon>&nbsp;换回人民币
          </el-button>
        </div>
      </div>
      <div class="hero__stats">
        <div class="hero__stat">
          <span>累计收入</span>
          <b class="ig-money ig-money--in">{{ formatPoints(w?.totalIncome) }}</b>
        </div>
        <div class="hero__stat">
          <span>累计支出</span>
          <b class="ig-money ig-money--out">{{ formatPoints(w?.totalExpense) }}</b>
        </div>
        <div class="hero__stat">
          <span>当前等级</span>
          <b>{{ w?.levelName ?? '—' }}</b>
        </div>
        <div class="hero__stat">
          <span>换回手续费</span>
          <b>{{ w ? formatPercent(w.withdrawFeeRate) : '—' }}</b>
          <em v-if="w && w.feeDiscountLabel">{{ w.feeDiscountLabel }}</em>
        </div>
      </div>
    </div>

    <el-alert
      class="wallet__sandbox" type="info" show-icon :closable="false"
      title="毕业设计沙箱演示"
      description="充值通过「微信收款码 + 确认到账」完成模拟，不产生任何真实资金流转；换回（提现）由管理员人工审核。"
    />

    <!-- 2/3. 充值面板 + 换回（提现）面板 -->
    <div class="wallet__ops">
      <el-card id="wallet-recharge" class="ig-card op" shadow="never">
        <template #header>
          <div class="op__head">
            <span class="op__title">充值 · 获取{{ point.unitLabel }}</span>
            <el-tag size="small" effect="plain" type="info">1 元 = {{ point.rate }} {{ point.unitLabel }}</el-tag>
          </div>
        </template>

        <div v-if="rechargeOptions.length" class="rc__tiers">
          <button
            v-for="opt in rechargeOptions" :key="opt" type="button"
            class="rc__tier" :class="{ 'is-active': rc.points === opt }"
            @click="rc.points = opt"
          >
            <b>{{ formatPoints(opt) }}</b>
            <span>≈ {{ point.cnyText(opt) }}</span>
          </button>
        </div>

        <el-form label-position="top" @submit.prevent>
          <el-form-item :label="`充值点数（${point.unitLabel}）`">
            <el-input-number
              v-model="rc.points" :min="1" :max="1000000" :step="100" :precision="0"
              controls-position="right" style="width: 100%"
            />
            <div class="rc__hint">
              <template v-if="rc.points && rc.points > 0">
                应付参考 <b>{{ formatMoney(point.toCny(rc.points)) }}</b>
              </template>
              <template v-if="point.config.rechargeMin > 0">，单笔不低于 {{ point.config.rechargeMin }} 点</template>
            </div>
          </el-form-item>
        </el-form>
        <el-button type="primary" class="op__submit" :loading="rc.creating" @click="doCreateOrder">
          创建充值订单
        </el-button>

        <!-- 收款码支付面板 -->
        <div v-if="activeOrder" class="pay">
          <div class="pay__head">
            <span class="mono">{{ activeOrder.orderNo }}</span>
            <StatusTag
              :label="activeOrder.statusLabel || rechargeOrderStatusLabel(activeOrder)"
              :type="rechargeOrderStatusTag(activeOrder.status)"
            />
          </div>
          <div class="pay__amount">
            应付 <b>{{ formatMoney(activeOrder.amountCny) }}</b>
            <span class="dim">
              （{{ formatPoints(activeOrder.points) }} · 汇率快照 1 元 = {{ activeOrder.exchangeRate }} 点 · {{ activeOrder.payChannel === 'WECHAT' ? '微信支付' : activeOrder.payChannel }}）
            </span>
          </div>

          <div v-if="activeQrSrc" class="pay__qr">
            <el-image
              :src="activeQrSrc" fit="contain" class="pay__qr-img"
              :preview-src-list="[activeQrSrc]" preview-teleported
            >
              <template #error>
                <div class="pay__qr-broken">
                  <el-icon><Picture /></el-icon>
                  <span>收款码图片加载失败</span>
                  <em>请让管理员在「系统参数」重新上传收款码</em>
                </div>
              </template>
            </el-image>
            <p class="pay__qr-tip" :class="{ 'is-demo': isDemoQr }">
              {{ isDemoQr
                ? '当前为演示占位收款码，不可扫描；正式环境请由管理员上传真实微信收款码'
                : '请使用微信扫一扫上方收款码，按应付金额转账后回来确认' }}
            </p>
          </div>
          <div v-else class="pay__qr-placeholder">
            <el-icon><CreditCard /></el-icon>
            <p>管理员尚未上传收款码</p>
            <span class="dim">可先创建订单并保持待支付，待平台在「系统参数」中上传微信收款码后，刷新本页即可完成支付确认。</span>
          </div>

          <div v-if="activeOrder.status === 'PENDING'" class="pay__actions">
            <el-button type="success" :loading="rc.busyId === activeOrder.id" @click="doConfirm(activeOrder)">
              我已完成支付，确认到账
            </el-button>
            <el-button plain :disabled="rc.busyId === activeOrder.id" @click="doCancel(activeOrder)">关闭订单</el-button>
          </div>
          <p v-if="activeOrder.status === 'PENDING' && !point.config.sandboxAutoConfirm" class="pay__manual">
            沙箱自助确认当前已关闭：点击「确认到账」后订单将转由管理员人工审核，审核通过才会入账。
          </p>
          <p v-else-if="activeOrder.status === 'PAID'" class="pay__paid">
            {{ activeOrder.confirmedBy ? (RECHARGE_CONFIRMED_BY_LABELS[activeOrder.confirmedBy] || activeOrder.confirmedBy) : '管理员审核' }} · {{ formatDateTime(activeOrder.paidAt) }} 已到账
          </p>
          <div class="pay__warn">毕业设计沙箱演示：确认到账为模拟行为，不产生真实资金流转</div>
        </div>
      </el-card>

      <el-card id="wallet-withdraw" class="ig-card op" shadow="never">
        <template #header>
          <div class="op__head">
            <span class="op__title">换回 · {{ point.unitLabel }} 转人民币</span>
            <el-tag size="small" effect="plain" type="warning">人工审核</el-tag>
          </div>
        </template>

        <el-alert
          v-if="!realnameVerified" type="error" show-icon :closable="false" class="op__alert"
          title="需要先完成实名认证"
        >
          出于资金安全要求，换回前必须实名认证且姓名与收款信息一致。
          <el-button link type="primary" @click="router.push('/profile')">前往认证</el-button>
        </el-alert>

        <el-form ref="wdFormRef" :model="wd.form" :rules="wdRules" label-position="top" :disabled="!realnameVerified">
          <el-form-item :label="`换回点数（${point.unitLabel}）`" prop="points">
            <el-input-number
              v-model="wd.form.points" :min="1" :max="Math.max(maxWithdraw, 1)" :step="100" :precision="0"
              controls-position="right" style="width: 100%"
            />
            <div class="wd__hint">
              当前可换回 <b>{{ formatPoints(maxWithdraw) }}</b>
              <template v-if="point.config.redeemMin > 0">，单笔不低于 {{ point.config.redeemMin }} 点</template>
              <template v-if="w">，手续费率 {{ formatPercent(w.withdrawFeeRate) }}（{{ w.feeDiscountLabel || '无折扣' }}）</template>
              <el-button link type="primary" size="small" @click="wd.form.points = Math.floor(maxWithdraw)">全部</el-button>
            </div>
          </el-form-item>

          <div v-if="wd.form.points && wd.form.points > 0" class="wd__calc">
            <div><span>手续费</span><b class="ig-money ig-money--out">{{ formatPoints(wdFeePoints) }}</b></div>
            <div><span>实际到账</span><b class="ig-money ig-money--in">{{ formatPoints(wdActualPoints) }}</b></div>
            <div><span>折合人民币</span><b>{{ formatMoney(wdActualCny) }}</b></div>
          </div>

          <el-form-item label="收款方式" prop="method">
            <el-radio-group v-model="wd.form.method">
              <el-radio-button v-for="o in WITHDRAW_METHOD_OPTIONS" :key="o.value" :value="o.value">{{ o.label }}</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="收款账号" prop="accountInfo">
            <el-input v-model="wd.form.accountInfo" placeholder="支付宝账号 / 微信号 / 银行卡号" maxlength="64" />
          </el-form-item>
          <el-form-item label="实名姓名" prop="realName">
            <el-input v-model="wd.form.realName" placeholder="须与认证姓名一致" maxlength="32" />
          </el-form-item>
        </el-form>
        <el-button type="primary" class="op__submit" :disabled="!realnameVerified" :loading="wd.busy" @click="doWithdraw">
          提交换回申请
        </el-button>
        <p class="wd__policy dim">管理员线下放款后，点数将从余额扣减；驳回时冻结点数原路退回余额。</p>
      </el-card>
    </div>

    <!-- 4. 充值订单 / 资金流水 / 提现记录 -->
    <el-card class="ig-card wallet__panel" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="充值订单" name="rc" />
        <el-tab-pane label="资金流水" name="txn" />
        <el-tab-pane label="提现记录" name="wd" />
      </el-tabs>

      <!-- 充值订单列表 -->
      <template v-if="tab === 'rc'">
        <div class="ig-flex-between wallet__toolbar">
          <el-select v-model="rcQuery.status" clearable placeholder="全部状态" style="width: 160px" @change="reloadRc">
            <el-option v-for="o in rcStatusOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-button link type="primary" :icon="Refresh" @click="reloadRc">刷新</el-button>
        </div>

        <ListSkeleton v-if="rcLoading" :rows="4" />
        <el-table v-else-if="rcPage.content.length" :data="rcPage.content" class="wallet__table">
          <el-table-column label="订单号" min-width="160">
            <template #default="{ row }"><span class="mono">{{ row.orderNo }}</span></template>
          </el-table-column>
          <el-table-column label="点数" width="130" align="right">
            <template #default="{ row }"><PointsText :value="row.points" :show-cny="false" /></template>
          </el-table-column>
          <el-table-column label="应付" width="110" align="right">
            <template #default="{ row }"><b class="ig-money ig-money--accent">{{ formatMoney(row.amountCny) }}</b></template>
          </el-table-column>
          <el-table-column label="汇率快照" width="110">
            <template #default="{ row }"><span class="dim">1 元 = {{ row.exchangeRate }} 点</span></template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <StatusTag :label="row.statusLabel || rechargeOrderStatusLabel(row)" :type="rechargeOrderStatusTag(row.status)" dot />
            </template>
          </el-table-column>
          <el-table-column label="确认方式" width="120">
            <template #default="{ row }">
              <span v-if="row.confirmedBy">{{ RECHARGE_CONFIRMED_BY_LABELS[row.confirmedBy] || row.confirmedBy }}</span>
              <span v-else class="dim">—</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="110">
            <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
          </el-table-column>
          <el-table-column label="操作" width="190">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button link type="primary" @click="openPayPanel(row)">收款码</el-button>
                <el-button link type="success" :disabled="rc.busyId === row.id" @click="doConfirm(row)">确认到账</el-button>
                <el-button link type="danger" :disabled="rc.busyId === row.id" @click="doCancel(row)">关闭</el-button>
              </template>
              <span v-else class="dim">{{ row.status === 'PAID' ? (row.paidAt ? formatDateTime(row.paidAt) + ' 到账' : '已到账') : '—' }}</span>
            </template>
          </el-table-column>
        </el-table>

        <EmptyState
          v-if="!rcLoading && !rcPage.content.length"
          text="还没有充值订单"
          hint="在上方「充值」面板选择档位或输入点数，创建订单后扫码支付并确认到账。"
          icon="Wallet"
        />

        <Pagination
          v-if="rcPage.totalElements > 0"
          :page="rcQuery.page" :size="rcQuery.size" :total="rcPage.totalElements"
          @update:page="(v: number) => { rcQuery.page = v; loadRc() }"
        />
      </template>

      <!-- 资金流水 -->
      <template v-else-if="tab === 'txn'">
        <div class="ig-flex-between wallet__toolbar">
          <el-select v-model="txnType" clearable placeholder="全部类型" style="width: 180px" @change="reloadTxn">
            <el-option v-for="o in txnTypeOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
          <el-button link type="primary" :icon="Refresh" @click="reloadTxn">刷新</el-button>
        </div>

        <ListSkeleton v-if="txnLoading" :rows="5" />
        <el-table v-else-if="txnPage.content.length" :data="txnPage.content" class="wallet__table">
          <el-table-column label="流水号" min-width="170">
            <template #default="{ row }"><span class="mono">{{ row.txnNo }}</span></template>
          </el-table-column>
          <el-table-column label="类型" width="130">
            <template #default="{ row }">
              <el-tag size="small" effect="plain" :type="row.direction === 'IN' ? 'success' : 'warning'">
                {{ row.typeLabel || TXN_TYPE_LABELS[row.type as TransactionType] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="点数" width="150" align="right">
            <template #default="{ row }">
              <div class="txn-cell">
                <span class="ig-money" :class="row.direction === 'IN' ? 'ig-money--in' : 'ig-money--out'">
                  {{ formatSignedPoints(row.amount, row.direction) }}
                </span>
                <span class="txn-cell__cny">≈ {{ formatMoney(row.amountCny) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="余额快照" width="130" align="right">
            <template #default="{ row }">{{ formatPoints(row.balanceAfter) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <StatusTag
                :label="row.status === 'SUCCESS' ? '成功' : row.status === 'PENDING' ? '处理中' : '失败'"
                :type="row.status === 'SUCCESS' ? 'success' : row.status === 'PENDING' ? 'warning' : 'danger'"
              />
            </template>
          </el-table-column>
          <el-table-column label="关联项目" width="100">
            <template #default="{ row }">
              <el-button v-if="row.projectId" link type="primary" @click="router.push(`/projects/${row.projectId}`)">
                查看
              </el-button>
              <span v-else class="dim">—</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="150" show-overflow-tooltip>
            <template #default="{ row }"><span class="dim">{{ row.remark || '—' }}</span></template>
          </el-table-column>
          <el-table-column label="时间" width="110">
            <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
          </el-table-column>
        </el-table>

        <EmptyState
          v-if="!txnLoading && !txnPage.content.length"
          text="还没有资金流水"
          hint="充值、托管付款、验收结算等操作都会在这里留下记录。"
          icon="Money"
        />

        <Pagination
          v-if="txnPage.totalElements > 0"
          :page="txnQuery.page" :size="txnQuery.size" :total="txnPage.totalElements"
          @update:page="(v: number) => { txnQuery.page = v; loadTxn() }"
        />
      </template>

      <!-- 提现记录 -->
      <template v-else>
        <ListSkeleton v-if="wdLoading" :rows="4" />
        <div v-if="!wdLoading && wdList.length" class="wd__list">
          <div v-for="r in wdList" :key="r.id" class="wd__row ig-card">
            <div class="wd__left">
              <div class="wd__amount">
                <span class="ig-money ig-money--out">{{ formatPoints(r.points) }}</span>
                <StatusTag :label="r.statusLabel || WITHDRAW_STATUS_LABELS[r.status]" :type="withdrawStatusTag(r.status)" dot />
              </div>
              <div class="wd__meta">
                <span>{{ r.methodLabel || WITHDRAW_METHOD_LABELS[r.method] }} · {{ r.accountInfo }}</span>
                <span>实名：{{ r.realName }}</span>
                <span>汇率 1 元 = {{ r.exchangeRate }} 点</span>
                <TimeText :value="r.createdAt" />
              </div>
              <div v-if="r.txnNo" class="wd__meta"><span class="mono">出金流水 {{ r.txnNo }}</span></div>
              <div v-if="r.adminRemark" class="wd__remark">审核备注：{{ r.adminRemark }}</div>
            </div>
            <div class="wd__right">
              <template v-if="r.status === 'APPROVED'">
                <div>手续费 <b class="ig-money ig-money--out">{{ formatPoints(r.feePoints) }}</b></div>
                <div>实际到账 <b class="ig-money ig-money--in">{{ formatPoints(r.actualPoints) }}</b></div>
                <div class="dim">折合 {{ formatMoney(r.actualCny) }}</div>
                <div class="dim" v-if="r.processedAt">{{ formatDateTime(r.processedAt) }} 处理</div>
              </template>
              <template v-else-if="r.status === 'PENDING'">
                <el-icon class="wd__spin"><Loading /></el-icon>
                <div class="dim">等待管理员审核，期间点数保持冻结</div>
                <div class="dim">审核通过后约可收到 {{ formatMoney(r.actualCny) }}</div>
              </template>
              <template v-else>
                <div class="dim">已驳回，冻结点数已退回余额</div>
              </template>
            </div>
          </div>
          <Pagination
            :page="wdQuery.page" :size="wdQuery.size" :total="wdTotal"
            @update:page="(v: number) => { wdQuery.page = v; loadWd() }"
          />
        </div>
        <EmptyState
          v-if="!wdLoading && !wdList.length"
          text="暂无提现申请"
          hint="余额满足条件后，在上方「换回」面板提交申请，由管理员审核放款。"
          icon="CreditCard"
        />
      </template>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Picture, Refresh } from '@element-plus/icons-vue'
import {
  cancelRechargeOrder, confirmRechargeOrder, createRechargeOrder, getWallet,
  listRechargeOrders, listTransactions, listWithdrawals, withdraw,
} from '@/api/wallet'
import { BizError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { usePointStore } from '@/stores/point'
import {
  optionsOf, rechargeOrderStatusTag, RECHARGE_CONFIRMED_BY_LABELS, RECHARGE_ORDER_STATUS_LABELS,
  TXN_TYPE_LABELS, WITHDRAW_METHOD_LABELS, WITHDRAW_STATUS_LABELS, WITHDRAW_METHOD_OPTIONS, withdrawStatusTag,
} from '@/utils/labels'
import { formatDateTime, formatMoney, formatPercent, formatPoints, formatSignedPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import PointsText from '@/components/common/PointsText.vue'
import type {
  PageResult, RechargeOrderStatus, RechargeOrderView, TransactionType, TransactionView,
  WalletView, WithdrawMethod, WithdrawView,
} from '@/types'

const router = useRouter()
const auth = useAuthStore()
const point = usePointStore()

const w = ref<WalletView | null>(null)
const loadingWallet = ref(true)
const tab = ref<'rc' | 'txn' | 'wd'>('rc')
const loadedOnce = reactive({ rc: false, txn: false, wd: false })

/* ---------------- 充值 ---------------- */
const rechargeOptions = computed(() => point.config.rechargeOptions ?? [])
const rc = reactive({
  points: undefined as number | undefined,
  creating: false,
  busyId: 0,
})
const activeOrder = ref<RechargeOrderView | null>(null)
const activeQrSrc = computed(() => activeOrder.value?.qrUrl || point.config.wechatQrUrl || '')
/**
 * 演示占位收款码判定：后端 DemoAssetInitializer 生成的图片固定命名为 wechat-qr-demo.png，
 * 它不是真实可扫描的收款码，因此 UI 必须明示「演示占位」，避免答辩/使用时误认成真实收款通道。
 */
const isDemoQr = computed(() => activeQrSrc.value.includes('wechat-qr-demo'))

const rcQuery = reactive({ page: 0, size: 10, status: '' as RechargeOrderStatus | '' })
const rcStatusOptions = optionsOf(RECHARGE_ORDER_STATUS_LABELS)
const rcPage = ref<PageResult<RechargeOrderView>>({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 })
const rcLoading = ref(false)

function rechargeOrderStatusLabel(o: RechargeOrderView): string {
  return o.statusLabel || RECHARGE_ORDER_STATUS_LABELS[o.status]
}

/* ---------------- 流水 ---------------- */
const txnTypeOptions = optionsOf(TXN_TYPE_LABELS)
const txnType = ref<TransactionType | ''>('')
const txnQuery = reactive({ page: 0, size: 10 })
const txnPage = ref<PageResult<TransactionView>>({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 })
const txnLoading = ref(false)

/* ---------------- 提现（换回） ---------------- */
const wdQuery = reactive({ page: 0, size: 8 })
const wdList = ref<WithdrawView[]>([])
const wdTotal = ref(0)
const wdLoading = ref(false)

const wd = reactive({
  busy: false,
  form: { points: undefined as number | undefined, method: 'ALIPAY' as WithdrawMethod, accountInfo: '', realName: '' },
})
const wdFormRef = ref<FormInstance>()

const realnameVerified = computed(() => auth.user?.realnameStatus === 'VERIFIED')
const maxWithdraw = computed(() => w.value?.withdrawableAmount ?? 0)
const feeRate = computed(() => w.value?.withdrawFeeRate ?? 0)
const wdFeePoints = computed(() => {
  const p = wd.form.points ?? 0
  return Math.round(p * feeRate.value * 100) / 100
})
const wdActualPoints = computed(() => Math.max(Math.round(((wd.form.points ?? 0) - wdFeePoints.value) * 100) / 100, 0))
const wdActualCny = computed(() => point.toCny(wdActualPoints.value))

const wdRules: FormRules = {
  points: [{
    validator: (_r, v: number | undefined, cb) => {
      if (!v || v <= 0) return cb(new Error(`请输入要换回的${point.unitLabel}数`))
      if (point.config.redeemMin > 0 && v < point.config.redeemMin) return cb(new Error(`单笔换回不低于 ${point.config.redeemMin} 点`))
      if (v > maxWithdraw.value) return cb(new Error(`超出可换回余额 ${formatPoints(maxWithdraw.value)}`))
      cb()
    },
    trigger: 'change',
  }],
  accountInfo: [{ required: true, message: '请填写收款账号', trigger: 'blur' }],
  realName: [{ required: true, message: '请填写与认证一致的实名姓名', trigger: 'blur' }],
}

/* ---------------- 数据加载 ---------------- */
async function loadWallet() {
  loadingWallet.value = true
  try {
    w.value = await getWallet()
  } catch { /* 拦截器已提示 */ } finally {
    loadingWallet.value = false
  }
}

async function loadRc() {
  rcLoading.value = true
  loadedOnce.rc = true
  try {
    rcPage.value = await listRechargeOrders({
      status: rcQuery.status || undefined,
      page: rcQuery.page, size: rcQuery.size,
    })
  } catch { /* 拦截器已提示 */ } finally {
    rcLoading.value = false
  }
}

async function loadTxn() {
  txnLoading.value = true
  loadedOnce.txn = true
  try {
    txnPage.value = await listTransactions({
      type: txnType.value || undefined,
      page: txnQuery.page, size: txnQuery.size,
    })
  } catch { /* 拦截器已提示 */ } finally {
    txnLoading.value = false
  }
}

async function loadWd() {
  wdLoading.value = true
  loadedOnce.wd = true
  try {
    const res = await listWithdrawals({ page: wdQuery.page, size: wdQuery.size })
    wdList.value = res.content
    wdTotal.value = res.totalElements
  } catch { /* 拦截器已提示 */ } finally {
    wdLoading.value = false
  }
}

function reloadRc() {
  rcQuery.page = 0
  loadRc()
}

function reloadTxn() {
  txnQuery.page = 0
  loadTxn()
}

function ensureTabLoaded() {
  if (tab.value === 'rc' && !loadedOnce.rc) void loadRc()
  if (tab.value === 'txn' && !loadedOnce.txn) void loadTxn()
  if (tab.value === 'wd' && !loadedOnce.wd) void loadWd()
}
watch(tab, ensureTabLoaded)

/** 资金变动后：余额 + 已加载过的列表统一刷新 */
async function refreshAfterMoneyChange() {
  const tasks: Promise<unknown>[] = [loadWallet()]
  if (loadedOnce.rc) tasks.push(loadRc())
  if (loadedOnce.txn) tasks.push(loadTxn())
  if (loadedOnce.wd) tasks.push(loadWd())
  await Promise.all(tasks)
}

/* ---------------- 充值操作 ---------------- */
function scrollToBlock(id: 'recharge' | 'withdraw') {
  document.getElementById(`wallet-${id}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function openPayPanel(order: RechargeOrderView) {
  activeOrder.value = order
  scrollToBlock('recharge')
}

async function doCreateOrder() {
  const pts = rc.points
  if (!pts || pts <= 0) {
    ElMessage.warning(`请输入要充值的${point.unitLabel}数`)
    return
  }
  if (point.config.rechargeMin > 0 && pts < point.config.rechargeMin) {
    ElMessage.warning(`单笔充值不低于 ${point.config.rechargeMin} 点`)
    return
  }
  rc.creating = true
  try {
    const order = await createRechargeOrder({ points: pts })
    activeOrder.value = order
    ElMessage.success(`订单已创建：${order.orderNo}，请扫码支付 ${formatMoney(order.amountCny)}`)
    if (loadedOnce.rc) await loadRc()
  } catch (e) {
    if (e instanceof BizError && e.code === 5007) {
      ElMessage.warning(e.message || `充值点数不合法，单笔不低于 ${point.config.rechargeMin} 点`)
    }
    /* 其余错误拦截器已提示 */
  } finally {
    rc.creating = false
  }
}

async function doConfirm(order: RechargeOrderView) {
  rc.busyId = order.id
  try {
    const res = await confirmRechargeOrder(order.id)
    if (activeOrder.value && activeOrder.value.id === res.id) activeOrder.value = res
    ElMessage.success(`到账成功：${formatPoints(res.points)} 已入账`)
    await refreshAfterMoneyChange()
  } catch (e) {
    if (e instanceof BizError && e.code === 5008) {
      ElMessage.warning('沙箱自助确认已关闭：该订单需管理员人工审核，审核通过后自动入账')
      await refreshAfterMoneyChange()
    }
    /* 其余错误拦截器已提示 */
  } finally {
    rc.busyId = 0
  }
}

async function doCancel(order: RechargeOrderView) {
  try {
    await ElMessageBox.confirm(
      `关闭后订单 ${order.orderNo} 将无法再确认到账，确定关闭吗？`,
      '关闭充值订单',
      { type: 'warning', confirmButtonText: '关闭订单', cancelButtonText: '再想想' },
    )
  } catch { return }
  rc.busyId = order.id
  try {
    const res = await cancelRechargeOrder(order.id)
    if (activeOrder.value && activeOrder.value.id === res.id) activeOrder.value = res
    ElMessage.success('订单已关闭')
    await refreshAfterMoneyChange()
  } catch { /* 拦截器已提示（状态已变化等） */ } finally {
    rc.busyId = 0
  }
}

/* ---------------- 提现操作 ---------------- */
async function doWithdraw() {
  const ok = wdFormRef.value ? await wdFormRef.value.validate().catch(() => false) : false
  if (!ok) return
  wd.busy = true
  try {
    const res = await withdraw({
      points: wd.form.points as number,
      method: wd.form.method,
      accountInfo: wd.form.accountInfo.trim(),
      realName: wd.form.realName.trim(),
    })
    ElMessage.success(`换回申请已提交：手续费 ${formatPoints(res.feePoints)}，审核通过后到账 ${formatPoints(res.actualPoints)}（约 ${formatMoney(res.actualCny)}）`)
    wd.form.points = undefined
    wd.form.accountInfo = ''
    wd.form.realName = ''
    tab.value = 'wd'
    await Promise.all([loadWallet(), loadWd()])
  } catch { /* 拦截器已提示（余额不足 / 未实名等） */ } finally {
    wd.busy = false
  }
}

onMounted(() => {
  void point.load()
  void loadWallet()
  void loadRc()
  if (!auth.user) void auth.fetchMe().catch(() => undefined)
})

watch(() => point.config.rechargeOptions, (opts) => {
  if (rc.points === undefined && opts.length) rc.points = opts[0]
}, { immediate: true })
</script>

<style scoped>
.wallet__hero {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: var(--ig-sp-5);
  padding: 28px 32px;
  background:
    radial-gradient(120% 160% at 0% 0%, var(--ig-jade-600) 0%, var(--ig-jade-800) 55%, #123325 100%);
  border: none;
  color: #fff;
  margin-bottom: var(--ig-sp-4);
}
.hero__label {
  font-size: var(--ig-fs-sm);
  opacity: 0.75;
}
.hero__balance {
  font-size: 44px;
  font-weight: 800;
  letter-spacing: 0.5px;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}
.hero__cny {
  margin-top: 4px;
  font-size: var(--ig-fs-sm);
  opacity: 0.8;
  font-variant-numeric: tabular-nums;
}
.hero__sub-rows {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 10px;
  font-size: var(--ig-fs-sm);
  opacity: 0.88;
}
.hero__sub-rows b {
  font-variant-numeric: tabular-nums;
}
.hero__inline-cny {
  font-style: normal;
  opacity: 0.75;
  margin-left: 4px;
  font-size: var(--ig-fs-xs);
}
.hero__divider {
  width: 1px;
  height: 14px;
  background: rgba(255, 255, 255, 0.35);
}
.hero__actions {
  margin-top: 18px;
  display: flex;
  gap: 12px;
}
.hero__stats {
  display: grid;
  grid-template-columns: repeat(2, minmax(130px, auto));
  gap: 18px 28px;
  align-content: center;
}
.hero__stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: var(--ig-fs-sm);
}
.hero__stat > span {
  opacity: 0.7;
}
.hero__stat b {
  font-size: var(--ig-fs-md);
  font-variant-numeric: tabular-nums;
}
.hero__stat em {
  font-style: normal;
  font-size: var(--ig-fs-xs);
  color: var(--ig-jade-200, #b9e6cd);
}
.wallet__sandbox {
  margin-bottom: var(--ig-sp-4);
}

/* ---- 操作面板（充值 / 换回） ---- */
.wallet__ops {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
  scroll-margin-top: 80px;
}
.op {
  padding-top: 4px;
  scroll-margin-top: 80px;
}
.op__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.op__title {
  font-size: var(--ig-fs-md);
  font-weight: 700;
  color: var(--ig-ink-800);
}
.op__alert {
  margin-bottom: 14px;
}
.op__submit {
  width: 100%;
  margin-top: 2px;
}
.rc__tiers {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-bottom: 16px;
}
.rc__tier {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 10px 6px;
  border: 1px solid var(--ig-line, #e5e7eb);
  border-radius: var(--ig-radius-md, 10px);
  background: var(--ig-bg-soft, #fafaf8);
  cursor: pointer;
  transition: all 0.15s ease;
  font: inherit;
  color: var(--ig-ink-700, #374151);
}
.rc__tier b {
  font-size: var(--ig-fs-base);
  font-variant-numeric: tabular-nums;
}
.rc__tier span {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.rc__tier:hover {
  border-color: var(--ig-jade-500);
  color: var(--ig-jade-700);
}
.rc__tier.is-active {
  border-color: var(--ig-jade-600);
  background: var(--ig-jade-50, #effaf3);
  color: var(--ig-jade-800);
  box-shadow: 0 0 0 1px var(--ig-jade-600) inset;
}
.rc__hint {
  margin-top: 6px;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.rc__hint b {
  color: var(--ig-accent-deep, #b45309);
}

/* ---- 收款码面板 ---- */
.pay {
  margin-top: 18px;
  padding: 16px;
  border: 1px solid var(--ig-line, #e5e7eb);
  border-radius: var(--ig-radius-md, 10px);
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.pay__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.pay__amount {
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-600);
}
.pay__amount b {
  font-size: var(--ig-fs-lg);
  color: var(--ig-accent-deep, #b45309);
  font-variant-numeric: tabular-nums;
}
.pay__qr {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}
.pay__qr-img {
  width: 190px;
  height: 190px;
  border: 1px solid var(--ig-line, #e5e7eb);
  border-radius: var(--ig-radius-sm, 8px);
  background: #fff;
}
.pay__qr-tip {
  margin: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.pay__qr-tip.is-demo {
  color: #b45309;
  font-weight: 600;
}
.pay__qr-broken {
  width: 190px;
  height: 190px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 1px dashed var(--ig-line, #d1d5db);
  border-radius: var(--ig-radius-sm, 8px);
  background: var(--ig-bg-soft, #f9fafb);
  color: var(--ig-ink-400);
  text-align: center;
  padding: 0 12px;
}
.pay__qr-broken .el-icon {
  font-size: 26px;
}
.pay__qr-broken span {
  font-size: var(--ig-fs-sm);
  font-weight: 600;
  color: var(--ig-ink-600);
}
.pay__qr-broken em {
  font-style: normal;
  font-size: var(--ig-fs-xs);
  line-height: 1.5;
}
.pay__qr-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 24px 16px;
  border: 1px dashed var(--ig-line, #d1d5db);
  border-radius: var(--ig-radius-md, 10px);
  color: var(--ig-ink-400);
  text-align: center;
}
.pay__qr-placeholder .el-icon {
  font-size: 28px;
}
.pay__qr-placeholder p {
  margin: 0;
  font-size: var(--ig-fs-base);
  font-weight: 600;
  color: var(--ig-ink-600);
}
.pay__qr-placeholder span {
  font-size: var(--ig-fs-xs);
  line-height: 1.6;
}
.pay__actions {
  display: flex;
  gap: 10px;
}
.pay__manual {
  margin: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-warning-600, #b7791f);
}
.pay__paid {
  margin: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-success-600, #15803d);
}
.pay__warn {
  padding: 8px 12px;
  border-radius: var(--ig-radius-sm, 8px);
  background: var(--ig-warning-50, #fdf6ec);
  color: var(--ig-warning-700, #92400e);
  font-size: var(--ig-fs-xs);
  font-weight: 600;
}

/* ---- 换回计算 ---- */
.wd__calc {
  display: flex;
  gap: 18px;
  padding: 10px 14px;
  margin: -6px 0 14px;
  border-radius: var(--ig-radius-sm, 8px);
  background: var(--ig-bg-soft, #fafaf8);
  font-size: var(--ig-fs-sm);
  flex-wrap: wrap;
}
.wd__calc > div {
  display: flex;
  gap: 6px;
  align-items: baseline;
}
.wd__calc span {
  color: var(--ig-ink-400);
}
.wd__calc b {
  font-variant-numeric: tabular-nums;
}
.wd__policy {
  margin: 10px 0 0;
  font-size: var(--ig-fs-xs);
  line-height: 1.6;
}

/* ---- 列表面板 ---- */
.wallet__panel {
  padding: 8px 24px 20px;
}
.wallet__toolbar {
  margin-bottom: 14px;
}
.wallet__table {
  width: 100%;
}
.txn-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
}
.txn-cell__cny {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.mono {
  font-family: 'JetBrains Mono', 'Consolas', monospace;
  font-size: 12px;
}
.dim {
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
}
.wd__list {
  display: flex;
  flex-direction: column;
  gap: var(--ig-sp-3);
}
.wd__row {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  padding: 18px 20px;
}
.wd__amount {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: var(--ig-fs-lg);
}
.wd__meta {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
}
.wd__remark {
  margin-top: 8px;
  font-size: var(--ig-fs-sm);
  color: var(--ig-warning-600, #b7791f);
  background: var(--ig-warning-50, #fdf6ec);
  padding: 6px 10px;
  border-radius: var(--ig-radius-sm);
  display: inline-block;
}
.wd__right {
  min-width: 200px;
  text-align: right;
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-500);
  display: flex;
  flex-direction: column;
  gap: 4px;
  justify-content: center;
}
.wd__spin {
  animation: spin 1s linear infinite;
  color: var(--ig-jade-500);
  font-size: 18px;
}
@keyframes spin {
  to { transform: rotate(360deg); }
}
.wd__hint {
  margin-top: 6px;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
@media (max-width: 1199.98px) {
  .wallet__hero {
    grid-template-columns: 1fr;
  }
  .wallet__ops {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 767.98px) {
  .wallet__hero {
    padding: 20px;
  }
  .hero__balance {
    font-size: 34px;
  }
  .wd__row {
    flex-direction: column;
  }
  .wd__right {
    text-align: left;
    min-width: 0;
  }
  .rc__tiers {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
