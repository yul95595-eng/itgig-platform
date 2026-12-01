<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, CircleClose, InfoFilled, Refresh } from '@element-plus/icons-vue'
import { approveRealname, pendingRealnames, rejectRealname } from '@/api/admin'
import type { AccountStatus, RealnameStatus, UserView } from '@/types'
import {
  ACCOUNT_STATUS_LABELS, REALNAME_STATUS_LABELS,
  accountStatusTag, realnameStatusTag,
} from '@/utils/labels'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'

const loading = ref(true)
const rows = ref<UserView[]>([])

async function load() {
  loading.value = true
  try {
    /* 后端返回 List（非分页） */
    rows.value = await pendingRealnames()
  } catch {
    /* 拦截器已提示 */
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function approve(row: UserView) {
  try {
    await ElMessageBox.confirm(
      `确认通过「${row.nickname}（${row.username}）」的实名认证申请？通过后其提现等功能将解除实名限制。`,
      '通过实名审核',
      { type: 'success', confirmButtonText: '通过', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await approveRealname(row.id)
    ElMessage.success('实名认证已通过')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

async function reject(row: UserView) {
  let reason = ''
  try {
    const r = await ElMessageBox.prompt(
      `驳回「${row.nickname}」的实名认证申请，将通知用户重新提交。`,
      '驳回实名审核',
      {
        inputPlaceholder: '请填写驳回原因（必填）',
        inputValidator: (v: string) => (v && v.trim() ? true : '驳回原因不能为空'),
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    reason = String(r.value ?? '').trim()
  } catch {
    return
  }
  try {
    await rejectRealname(row.id, reason)
    ElMessage.success('实名申请已驳回')
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(load)
</script>

<template>
  <section class="rn">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">实名审核</h1>
        <p class="ig-page-head__sub">处理用户提交的实名认证申请</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </header>

    <el-alert class="rn__notice" type="info" :closable="false" show-icon :icon="InfoFilled">
      <template #title>
        证件姓名与证件号码由后端安全留存，接口不回传给管理端页面；请按账号资料（昵称、注册手机、邮箱）完成核验后再裁决。
      </template>
    </el-alert>

    <div class="ig-card rn__table">
      <ListSkeleton v-if="loading" variant="table" :rows="4" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }"><UserCell :user="row" :link="false" /></template>
        </el-table-column>
        <el-table-column label="用户名" min-width="120">
          <template #default="{ row }"><span class="mono">{{ row.username }}</span></template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="190" show-overflow-tooltip />
        <el-table-column label="注册手机" min-width="130">
          <template #default="{ row }">
            <span class="mono">{{ row.phone || '未填写' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="账号状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="ACCOUNT_STATUS_LABELS[row.accountStatus as AccountStatus]" :type="accountStatusTag(row.accountStatus)" dot />
          </template>
        </el-table-column>
        <el-table-column label="实名状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="REALNAME_STATUS_LABELS[row.realnameStatus as RealnameStatus]" :type="realnameStatusTag(row.realnameStatus)" dot />
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="112">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="success" :icon="CircleCheck" @click="approve(row)">通过</el-button>
            <el-button link type="danger" :icon="CircleClose" @click="reject(row)">驳回</el-button>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="暂无待审核的实名申请"
        hint="用户在「个人中心 - 实名认证」提交申请后，会进入此队列等待裁决。"
        icon="Postcard"
      />
    </div>
  </section>
</template>

<style scoped>
.rn__notice {
  margin-bottom: var(--ig-sp-4);
  border-radius: var(--ig-radius-lg);
}
.rn__table {
  padding: var(--ig-sp-2) var(--ig-sp-4) var(--ig-sp-4);
}
.mono {
  font-family: var(--ig-font-mono);
  font-size: 12px;
}
</style>
