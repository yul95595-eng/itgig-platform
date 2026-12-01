<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleClose, Lock, Refresh, Search, Unlock } from '@element-plus/icons-vue'
import { listUsers, setUserStatus } from '@/api/admin'
import type { AccountStatus, PageResult, RealnameStatus, Role, UserView } from '@/types'
import {
  ACCOUNT_STATUS_LABELS, ROLE_LABELS, REALNAME_STATUS_LABELS,
  accountStatusTag, optionsOf, realnameStatusTag,
} from '@/utils/labels'
import { formatPoints } from '@/utils/format'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import StatusTag from '@/components/common/StatusTag.vue'
import TimeText from '@/components/common/TimeText.vue'
import UserCell from '@/components/common/UserCell.vue'

const loading = ref(true)
const rows = ref<UserView[]>([])
const total = ref(0)
const query = reactive({
  role: '' as Role | '',
  status: '' as AccountStatus | '',
  q: '',
  page: 0,
  size: 10,
})

async function load() {
  loading.value = true
  try {
    const res: PageResult<UserView> = await listUsers({
      role: query.role || undefined,
      status: query.status || undefined,
      q: query.q.trim() || undefined,
      page: query.page,
      size: query.size,
    })
    rows.value = res.content
    total.value = res.totalElements
  } catch {
    /* 拦截器已提示 */
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 0
  load()
}

function reset() {
  query.role = ''
  query.status = ''
  query.q = ''
  query.page = 0
  load()
}

function isAdmin(row: UserView) {
  return row.roles.includes('ADMIN')
}

async function changeStatus(row: UserView, next: AccountStatus) {
  const verb = next === 'FROZEN' ? '冻结' : next === 'BANNED' ? '封禁' : '恢复'
  const tip =
    next === 'FROZEN'
      ? '冻结后该账号将被限制登录与交易，可随时恢复。'
      : next === 'BANNED'
        ? '封禁为最严处置，账号将被全面禁用，请谨慎操作。'
        : '恢复后账号将重新可以登录与交易。'
  try {
    await ElMessageBox.confirm(`确认${verb}用户「${row.nickname}（${row.username}）」？${tip}`, `${verb}确认`, {
      type: next === 'ACTIVE' ? 'success' : 'warning',
      confirmButtonText: `确认${verb}`,
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await setUserStatus(row.id, next)
    ElMessage.success(`用户已${verb}`)
    load()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(load)
</script>

<template>
  <section class="users">
    <header class="ig-page-head">
      <div>
        <h1 class="ig-page-head__title">用户管理</h1>
        <p class="ig-page-head__sub">检索平台账号，处置冻结、封禁与恢复等状态变更</p>
      </div>
    </header>

    <div class="ig-card users__toolbar">
      <el-select v-model="query.role" placeholder="全部角色" clearable class="users__sel" @change="search">
        <el-option v-for="o in optionsOf(ROLE_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-select v-model="query.status" placeholder="全部账号状态" clearable class="users__sel" @change="search">
        <el-option v-for="o in optionsOf(ACCOUNT_STATUS_LABELS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-input
        v-model="query.q"
        placeholder="搜索昵称 / 用户名 / 邮箱"
        clearable
        class="users__q"
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <div class="ig-grow" />
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button :icon="Refresh" plain @click="reset">重置</el-button>
    </div>

    <div class="ig-card users__table">
      <ListSkeleton v-if="loading" variant="table" :rows="6" />

      <el-table v-else-if="rows.length" :data="rows" style="width: 100%">
        <el-table-column prop="id" label="ID" width="64" />
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }"><UserCell :user="row" :link="false" /></template>
        </el-table-column>
        <el-table-column label="用户名" min-width="110">
          <template #default="{ row }"><span class="mono">{{ row.username }}</span></template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
        <el-table-column label="角色" width="120">
          <template #default="{ row }">
            <el-tag v-for="r in row.roles" :key="r" size="small" effect="plain" class="role-tag">
              {{ ROLE_LABELS[r as Role] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="账号状态" width="96">
          <template #default="{ row }">
            <StatusTag :label="ACCOUNT_STATUS_LABELS[row.accountStatus as AccountStatus]" :type="accountStatusTag(row.accountStatus)" dot />
          </template>
        </el-table-column>
        <el-table-column label="实名" width="90">
          <template #default="{ row }">
            <StatusTag :label="REALNAME_STATUS_LABELS[row.realnameStatus as RealnameStatus]" :type="realnameStatusTag(row.realnameStatus)" />
          </template>
        </el-table-column>
        <el-table-column label="等级" width="88">
          <template #default="{ row }">
            <span class="dim">{{ row.levelName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="完成项目" width="80" align="center">
          <template #default="{ row }">{{ row.completedProjects }}</template>
        </el-table-column>
        <el-table-column label="成长值" width="88" align="right">
          <template #default="{ row }"><span class="mono">{{ row.growthValue }}</span></template>
        </el-table-column>
        <el-table-column label="累计收入（点）" width="130" align="right">
          <template #default="{ row }">{{ formatPoints(row.totalEarned) }}</template>
        </el-table-column>
        <el-table-column label="注册时间" width="110">
          <template #default="{ row }"><TimeText :value="row.createdAt" /></template>
        </el-table-column>
        <el-table-column label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <template v-if="isAdmin(row)">
              <span class="dim">管理员账号</span>
            </template>
            <template v-else-if="row.accountStatus === 'ACTIVE'">
              <el-button link type="warning" :icon="Lock" @click="changeStatus(row, 'FROZEN')">冻结</el-button>
              <el-button link type="danger" :icon="CircleClose" @click="changeStatus(row, 'BANNED')">封禁</el-button>
            </template>
            <template v-else-if="row.accountStatus === 'FROZEN'">
              <el-button link type="success" :icon="Unlock" @click="changeStatus(row, 'ACTIVE')">恢复</el-button>
              <el-button link type="danger" :icon="CircleClose" @click="changeStatus(row, 'BANNED')">封禁</el-button>
            </template>
            <template v-else>
              <el-button link type="success" :icon="Unlock" @click="changeStatus(row, 'ACTIVE')">解封</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else
        text="没有符合条件的用户"
        hint="调整角色 / 状态筛选或更换关键词后重试。"
        icon="User"
      >
        <template #action>
          <el-button plain @click="reset">重置筛选</el-button>
        </template>
      </EmptyState>

      <Pagination
        v-if="total > 0"
        :page="query.page"
        :size="query.size"
        :total="total"
        @update:page="(v: number) => { query.page = v; load() }"
      />
    </div>
  </section>
</template>

<style scoped>
.users__toolbar {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  margin-bottom: var(--ig-sp-4);
  flex-wrap: wrap;
}
.users__sel {
  width: 150px;
}
.users__q {
  width: 260px;
}
.users__table {
  padding: var(--ig-sp-2) var(--ig-sp-4) var(--ig-sp-4);
}
.role-tag + .role-tag {
  margin-left: 4px;
}
.mono {
  font-family: var(--ig-font-mono);
  font-size: 12px;
}
.dim {
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
}
@media (max-width: 767px) {
  .users__q,
  .users__sel {
    width: 100%;
  }
}
</style>
