<template>
  <div class="ig-page growth">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">我的等级</h1>
      <p class="ig-page-head__sub">成长值来自真实协作表现：完单、五星好评与每日签到都会累积信誉，等级越高服务费折扣越大。</p>
    </div>

    <ListSkeleton v-if="loading" :rows="3" />

    <template v-else-if="g">
      <!-- 等级总览 -->
      <div class="growth__hero ig-card">
        <div class="lv-badge">
          <span class="lv-badge__no">Lv{{ g.level }}</span>
          <span class="lv-badge__name">{{ g.levelName }}</span>
        </div>

        <div class="growth__progress">
          <template v-if="g.nextLevelThreshold !== null">
            <div class="ig-flex-between progress-head">
              <span>当前成长值 <b class="num">{{ g.growthValue }}</b></span>
              <span class="dim">升级至 Lv{{ g.level + 1 }} 需 {{ g.nextLevelThreshold }}</span>
            </div>
            <el-progress
              :percentage="Math.min(g.progressPercent, 100)" :stroke-width="14" striped striped-flow
              :duration="24" color="linear-gradient(90deg, var(--ig-jade-500), var(--ig-jade-300))"
            />
            <p class="progress-foot dim">
              还差 <b class="num need">{{ Math.max(g.nextLevelThreshold - g.growthValue, 0) }}</b> 点成长值即可升级
            </p>
          </template>
          <template v-else>
            <div class="progress-head"><span>当前成长值 <b class="num">{{ g.growthValue }}</b></span></div>
            <el-result icon="success" title="已达最高等级" sub-title="Lv6 专家开发者 —— 你已站在平台信誉的顶端" :style="{ padding: '8px 0 0' }" />
          </template>
        </div>

        <div class="growth__checkin">
          <el-button
            type="primary" size="large" round :loading="checking" :disabled="checkedToday"
            @click="doCheckin"
          >
            <el-icon><Sunrise /></el-icon>&nbsp;{{ checkedToday ? '今日已签到' : '每日签到 +5' }}
          </el-button>
          <p class="dim checkin-tip">连续签到不断累积，重复签到平台会提示。</p>
        </div>
      </div>

      <!-- 关键指标 -->
      <div class="ig-grid ig-grid--4 growth__stats">
        <StatCard label="成长值" :value="g.growthValue" icon="TrendCharts" tone="jade" />
        <StatCard label="累计完成项目" :value="g.completedCount" icon="CircleCheck" tone="blue" />
        <StatCard label="收到五星好评" :value="g.fiveStarCount" icon="Star" tone="amber" />
        <StatCard label="当前服务费折扣" :value="formatPercent(g.feeDiscount)" icon="Discount" tone="ink" />
      </div>

      <div class="growth__grid">
        <!-- 等级权益 -->
        <el-card class="ig-card" shadow="never">
          <template #header><span class="ig-section-title" style="margin: 0">当前等级权益</span></template>
          <ul v-if="g.benefits.length" class="benefit-list">
            <li v-for="(b, i) in g.benefits" :key="i">
              <el-icon color="var(--ig-jade-500)"><Select /></el-icon><span>{{ b }}</span>
            </li>
          </ul>
          <EmptyState v-else text="暂无额外权益" hint="达到更高等级后可解锁服务费折扣与展示加权。" icon="Medal" />
        </el-card>

        <!-- 升级规则 -->
        <el-card class="ig-card" shadow="never">
          <template #header><span class="ig-section-title" style="margin: 0">等级阶梯</span></template>
          <div class="lv-table">
            <div
              v-for="(name, i) in LEVEL_NAMES" :key="i"
              class="lv-row" :class="{ 'lv-row--cur': g.level === i + 1, 'lv-row--passed': g.level > i + 1 }"
            >
              <span class="lv-row__no">Lv{{ i + 1 }}</span>
              <span class="lv-row__name">{{ name }}</span>
              <span class="lv-row__th">≥ {{ LEVEL_THRESHOLDS[i] }} 成长值</span>
              <el-icon v-if="g.level === i + 1" class="lv-row__flag" color="var(--ig-jade-600)"><Position /></el-icon>
              <el-icon v-else-if="g.level > i + 1" class="lv-row__flag" color="var(--ig-ink-300)"><CircleCheck /></el-icon>
            </div>
          </div>
          <p class="rule-note dim">
            成长值口径：项目成功结算、收到高星评价、每日签到等均会加分；违规取消、纠纷败诉可能扣分，具体以平台结算记录为准。
          </p>
        </el-card>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { checkin, getGrowth } from '@/api/growth'
import { LEVEL_NAMES, LEVEL_THRESHOLDS } from '@/utils/labels'
import { formatPercent } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import StatCard from '@/components/common/StatCard.vue'
import type { GrowthView as GrowthViewType } from '@/types'

const g = ref<GrowthViewType | null>(null)
const loading = ref(true)
const checking = ref(false)
/** 本次会话内是否已签到（后端 5006 也会拦截重复签到，由提示兜底） */
const checkedToday = ref(false)

async function load() {
  loading.value = true
  try {
    g.value = await getGrowth()
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

async function doCheckin() {
  checking.value = true
  try {
    g.value = await checkin()
    checkedToday.value = true
    ElMessage.success(`签到成功，当前成长值 ${g.value.growthValue}`)
  } catch {
    /* 5006 重复签到等错误，拦截器已中文提示 */
  } finally {
    checking.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.growth__hero {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr) 220px;
  gap: var(--ig-sp-5);
  align-items: center;
  padding: 30px 34px;
  margin-bottom: var(--ig-sp-4);
  background:
    radial-gradient(90% 200% at 8% 0%, rgba(47, 158, 99, 0.09) 0%, transparent 60%),
    var(--ig-card);
}
.lv-badge {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.lv-badge__no {
  font-size: 46px;
  font-weight: 800;
  color: var(--ig-jade-600);
  letter-spacing: 1px;
  line-height: 1;
}
.lv-badge__name {
  font-size: var(--ig-fs-lg);
  font-weight: 600;
}
.progress-head b.num,
.progress-foot b.num {
  color: var(--ig-ink-800);
  font-size: var(--ig-fs-md);
  font-variant-numeric: tabular-nums;
}
.progress-foot {
  margin: 10px 0 0;
  font-size: var(--ig-fs-sm);
}
.need {
  color: var(--ig-accent-deep, #b45309) !important;
}
.dim {
  color: var(--ig-ink-400);
}
.growth__checkin {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.checkin-tip {
  font-size: var(--ig-fs-xs);
}
.growth__stats {
  margin-bottom: var(--ig-sp-4);
}
.growth__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--ig-sp-4);
}
.growth__grid :deep(.el-card__header) {
  padding: 16px 22px;
  border-bottom: 1px solid var(--ig-ink-100);
}
.benefit-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.benefit-list li {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  font-size: var(--ig-fs-sm);
  line-height: 1.6;
}
.lv-table {
  display: flex;
  flex-direction: column;
}
.lv-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  border-radius: var(--ig-radius);
  transition: background 0.2s;
}
.lv-row:nth-child(odd) {
  background: var(--ig-ink-50);
}
.lv-row--cur {
  background: var(--ig-jade-50, #eef8f1);
  outline: 1px solid var(--ig-jade-200, #cfe9d9);
}
.lv-row--passed .lv-row__name {
  color: var(--ig-ink-400);
}
.lv-row__no {
  font-weight: 700;
  color: var(--ig-jade-700, #2b7a4d);
  min-width: 34px;
}
.lv-row__name {
  flex: 1;
  font-weight: 600;
}
.lv-row__th {
  font-size: var(--ig-fs-sm);
  color: var(--ig-ink-400);
  font-variant-numeric: tabular-nums;
}
.lv-row__flag {
  font-size: 15px;
}
.rule-note {
  margin: 14px 0 0;
  font-size: var(--ig-fs-xs);
  line-height: 1.6;
}
@media (max-width: 1199.98px) {
  .growth__hero {
    grid-template-columns: 1fr;
    gap: var(--ig-sp-4);
  }
  .growth__checkin {
    align-items: flex-start;
  }
}
@media (max-width: 767.98px) {
  .growth__grid {
    grid-template-columns: 1fr;
  }
}
</style>
