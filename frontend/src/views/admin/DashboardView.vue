<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { Refresh } from '@element-plus/icons-vue'
import { getStats } from '@/api/admin'
import type { AdminStatsView } from '@/types'
import { formatPoints } from '@/utils/format'
import StatCard from '@/components/common/StatCard.vue'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'

/** 与设计令牌 --ig-chart-1..8 同源的色板 */
const CHART_COLORS = ['#16876F', '#D98E2B', '#4E86C4', '#35A56C', '#D2544B', '#7A5FA6', '#2E8C8C', '#B87320']

const router = useRouter()
const stats = ref<AdminStatsView | null>(null)
const loading = ref(true)
const failed = ref(false)

const pieEl = ref<HTMLElement | null>(null)
const trendEl = ref<HTMLElement | null>(null)
let pieChart: ReturnType<typeof echarts.init> | null = null
let trendChart: ReturnType<typeof echarts.init> | null = null

function renderCharts() {
  const s = stats.value
  if (!s) return

  if (pieEl.value) {
    pieChart?.dispose()
    pieChart = echarts.init(pieEl.value)
    pieChart.setOption({
      color: CHART_COLORS,
      tooltip: { trigger: 'item', formatter: '{b}：{c} 个（{d}%）' },
      legend: {
        bottom: 0,
        icon: 'circle',
        itemWidth: 9,
        itemHeight: 9,
        textStyle: { color: '#5C6E66', fontSize: 12 },
      },
      series: [
        {
          type: 'pie',
          radius: ['48%', '72%'],
          center: ['50%', '44%'],
          itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 6 },
          label: { show: false },
          emphasis: { scaleSize: 6, label: { show: true, fontWeight: 700, formatter: '{b}\n{d}%' } },
          data: s.categoryDistribution,
        },
      ],
    })
  }

  if (trendEl.value) {
    trendChart?.dispose()
    trendChart = echarts.init(trendEl.value)
    const dates = s.trend.map((t) => (t.date && t.date.length >= 10 ? t.date.slice(5) : t.date))
    trendChart.setOption({
      color: [CHART_COLORS[2], CHART_COLORS[1]],
      tooltip: { trigger: 'axis' },
      legend: {
        top: 0,
        right: 4,
        icon: 'roundRect',
        itemWidth: 12,
        itemHeight: 8,
        textStyle: { color: '#5C6E66', fontSize: 12 },
      },
      grid: { left: 8, right: 8, top: 40, bottom: 4, containLabel: true },
      xAxis: {
        type: 'category',
        data: dates,
        axisLine: { lineStyle: { color: '#D5DEDA' } },
        axisTick: { show: false },
        axisLabel: { color: '#7E9188', fontSize: 11 },
      },
      yAxis: [
        {
          type: 'value',
          name: '发布（条）',
          nameTextStyle: { color: '#7E9188', fontSize: 11 },
          axisLabel: { color: '#7E9188', fontSize: 11 },
          splitLine: { lineStyle: { color: 'rgba(23,35,31,0.06)' } },
        },
        {
          type: 'value',
          name: '成交（点）',
          nameTextStyle: { color: '#7E9188', fontSize: 11 },
          axisLabel: {
            color: '#7E9188',
            fontSize: 11,
            formatter: (v: number) => (v >= 10000 ? `${(v / 10000).toFixed(1)}万` : String(v)),
          },
          splitLine: { show: false },
        },
      ],
      series: [
        {
          name: '发布需求',
          type: 'bar',
          barMaxWidth: 18,
          itemStyle: { borderRadius: [4, 4, 0, 0], color: CHART_COLORS[2] },
          data: s.trend.map((t) => t.count),
        },
        {
          name: '成交点数',
          type: 'line',
          yAxisIndex: 1,
          smooth: true,
          symbol: 'circle',
          symbolSize: 6,
          lineStyle: { width: 2.2, color: CHART_COLORS[1] },
          areaStyle: { opacity: 0.06 },
          data: s.trend.map((t) => t.amount),
        },
      ],
    })
  }
}

async function load() {
  loading.value = true
  failed.value = false
  try {
    stats.value = await getStats()
    await nextTick()
    renderCharts()
  } catch {
    failed.value = true
    stats.value = null
  } finally {
    loading.value = false
  }
}

function onResize() {
  pieChart?.resize()
  trendChart?.resize()
}

function goTodo(path: string) {
  router.push(path).catch(() => undefined)
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})
onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  pieChart?.dispose()
  trendChart?.dispose()
  pieChart = null
  trendChart = null
})
</script>

<template>
  <section class="dash">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">平台数据看板</h1>
        <p class="ig-page-head__sub">全站交易、供需与资源点的核心指标实时汇总</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <ListSkeleton v-if="loading" variant="card" :rows="8" />

    <EmptyState
      v-else-if="failed || !stats"
      text="看板数据加载失败"
      hint="请确认后端服务已启动，或稍后重试。"
      icon="Odometer"
    >
      <template #action>
        <el-button type="primary" :icon="Refresh" @click="load">重新加载</el-button>
      </template>
    </EmptyState>

    <template v-else>
      <div class="ig-grid--4 dash__stats">
        <StatCard label="注册用户" :value="stats.totalUsers" :sub="`客户 ${stats.totalClients} · 开发者 ${stats.totalDevelopers} · 管理员 ${stats.totalAdmins}`" icon="User" tone="jade" />
        <StatCard label="需求总量" :value="stats.totalRequirements" :sub="`招募中 ${stats.openRequirements} 条`" icon="Document" tone="blue" />
        <StatCard label="投标总量" :value="stats.totalProposals" sub="开发者累计投标" icon="Postcard" tone="amber" />
        <StatCard label="项目总量" :value="stats.totalProjects" :sub="`进行中 ${stats.activeProjects} · 已完成 ${stats.completedProjects}`" icon="Briefcase" tone="ink" />
        <StatCard label="流通资源点" :value="formatPoints(stats.totalPointsInCirculation)" sub="全平台用户余额合计" icon="Coins" tone="jade" />
        <StatCard label="累计充值点数" :value="formatPoints(stats.rechargedPoints)" sub="充值订单到账合计" icon="WalletFilled" tone="blue" />
        <StatCard label="待充值点数" :value="formatPoints(stats.pendingRechargeAmount)" sub="待支付充值订单合计" icon="Clock" tone="amber" />
        <StatCard label="平台 GMV" :value="formatPoints(stats.gmv)" sub="托管成交总额（点）" icon="Money" tone="jade" />
        <StatCard label="平台服务收入" :value="formatPoints(stats.platformRevenue)" sub="按成交费率计提（点）" icon="TrendCharts" tone="amber" />
        <StatCard label="待审提现点数" :value="formatPoints(stats.pendingWithdrawAmount)" sub="冻结待放款" icon="Wallet" tone="red" />
        <StatCard label="仲裁中纠纷" :value="stats.pendingDisputes" sub="需人工裁决" icon="Flag" tone="red" />
      </div>

      <div class="ig-grid--3 dash__todo">
        <div class="todo-card ig-card ig-card--hover" @click="goTodo('/admin/requirements')">
          <div class="todo-card__num">{{ stats.pendingModeration }}</div>
          <div class="todo-card__body">
            <p class="todo-card__label">待审核需求</p>
            <p class="todo-card__hint">去「需求审核」处理上架申请</p>
          </div>
          <el-icon class="todo-card__arrow"><ArrowRight /></el-icon>
        </div>
        <div class="todo-card ig-card ig-card--hover" @click="goTodo('/admin/realnames')">
          <div class="todo-card__num">{{ stats.pendingRealname }}</div>
          <div class="todo-card__body">
            <p class="todo-card__label">待审核实名认证</p>
            <p class="todo-card__hint">去「实名审核」核验身份申请</p>
          </div>
          <el-icon class="todo-card__arrow"><ArrowRight /></el-icon>
        </div>
        <div class="todo-card ig-card ig-card--hover" @click="goTodo('/admin/disputes')">
          <div class="todo-card__num">{{ stats.pendingDisputes }}</div>
          <div class="todo-card__body">
            <p class="todo-card__label">仲裁中纠纷</p>
            <p class="todo-card__hint">去「纠纷仲裁」裁决托管分账</p>
          </div>
          <el-icon class="todo-card__arrow"><ArrowRight /></el-icon>
        </div>
      </div>

      <div class="ig-grid--2 dash__charts">
        <div class="ig-card chart-card">
          <h3 class="ig-section-title">需求品类分布</h3>
          <div ref="pieEl" class="chart-box" />
        </div>
        <div class="ig-card chart-card">
          <h3 class="ig-section-title">近期发布与成交趋势</h3>
          <div ref="trendEl" class="chart-box" />
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.dash__stats {
  margin-bottom: var(--ig-sp-5);
}
.dash__todo {
  margin-bottom: var(--ig-sp-5);
}
.todo-card {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-4);
  padding: var(--ig-sp-4);
  cursor: pointer;
}
.todo-card__num {
  font-family: var(--ig-font-mono);
  font-size: var(--ig-fs-2xl);
  font-weight: 800;
  color: var(--ig-jade-600);
  min-width: 56px;
  text-align: center;
}
.todo-card__body {
  flex: 1;
  min-width: 0;
}
.todo-card__label {
  margin: 0;
  font-size: var(--ig-fs-base);
  font-weight: 700;
  color: var(--ig-ink-800);
}
.todo-card__hint {
  margin: 2px 0 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.todo-card__arrow {
  color: var(--ig-ink-300);
  flex: none;
}
.dash__charts {
  align-items: stretch;
}
.chart-card {
  padding: var(--ig-sp-4);
  display: flex;
  flex-direction: column;
}
.chart-box {
  height: 320px;
  width: 100%;
  margin-top: var(--ig-sp-2);
}
@media (max-width: 767px) {
  .chart-box {
    height: 260px;
  }
}
</style>
