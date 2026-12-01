<template>
  <div class="ig-page notif">
    <div class="ig-page-head ig-flex-between" style="align-items: flex-end">
      <div>
        <h1 class="ig-page-head__title">通知中心</h1>
        <p class="ig-page-head__sub">审核结果、投标动态、资金变动与项目节点都会在这里留痕。</p>
      </div>
      <div class="notif__tools">
        <el-checkbox v-model="unreadOnly" @change="reload">只看未读</el-checkbox>
        <el-select v-model="type" clearable placeholder="全部类型" style="width: 150px" @change="reload">
          <el-option v-for="o in typeOptions" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-button :disabled="!store.unreadNotifications" :loading="marking" @click="doMarkAll">
          <el-icon><Select /></el-icon>&nbsp;全部已读
        </el-button>
      </div>
    </div>

    <ListSkeleton v-if="loading" :rows="6" />

    <template v-else>
      <div v-if="list.length" class="notif__list">
        <div
          v-for="n in list" :key="n.id"
          class="notif__row ig-card" :class="{ 'is-unread': !n.readFlag }"
        >
          <span class="notif__icon" :class="`icon--${n.type.toLowerCase()}`">
            <el-icon :size="16"><component :is="iconOf(n.type)" /></el-icon>
          </span>
          <div class="notif__main" @click="open(n)">
            <div class="notif__top">
              <b class="notif__title">{{ n.title }}</b>
              <el-tag size="small" effect="plain" round>{{ n.typeLabel || NOTIFICATION_TYPE_LABELS[n.type] }}</el-tag>
              <span v-if="!n.readFlag" class="notif__dot" />
            </div>
            <p class="notif__content">{{ n.content }}</p>
            <div class="notif__foot">
              <TimeText :value="n.createdAt" />
              <el-button v-if="n.link" link type="primary" size="small">查看详情 →</el-button>
            </div>
          </div>
          <div class="notif__acts">
            <el-button v-if="!n.readFlag" link size="small" @click="markOne(n)">标为已读</el-button>
            <el-button link size="small" type="danger" @click="remove(n)">删除</el-button>
          </div>
        </div>

        <Pagination
          :page="query.page" :size="query.size" :total="total"
          @update:page="(v: number) => { query.page = v; load() }"
        />
      </div>

      <EmptyState
        v-else
        :text="unreadOnly ? '没有未读通知' : '暂时没有任何通知'"
        hint="平台审核、项目节点与资金动作发生时，通知会实时送达这里。"
        icon="Bell"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteNotification, listNotifications, markNotificationRead } from '@/api/notifications'
import { useNotificationStore } from '@/stores/notification'
import { NOTIFICATION_TYPE_LABELS, optionsOf } from '@/utils/labels'
import ListSkeleton from '@/components/common/ListSkeleton.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import Pagination from '@/components/common/Pagination.vue'
import TimeText from '@/components/common/TimeText.vue'
import type { NotificationType, NotificationView } from '@/types'

const router = useRouter()
const store = useNotificationStore()

const typeOptions = optionsOf(NOTIFICATION_TYPE_LABELS)
const typeIcon: Record<NotificationType, string> = {
  SYSTEM: 'Setting',
  REQUIREMENT: 'Document',
  PROPOSAL: 'Tickets',
  PROJECT: 'Briefcase',
  PAYMENT: 'Money',
  MESSAGE: 'ChatDotRound',
  REVIEW: 'Star',
  ADMIN: 'Stamp',
}
const iconOf = (t: NotificationType) => typeIcon[t] ?? 'Bell'

const type = ref<NotificationType | ''>('')
const unreadOnly = ref(false)
const query = reactive({ page: 0, size: 12 })

const list = ref<NotificationView[]>([])
const total = ref(0)
const loading = ref(true)
const marking = ref(false)

async function load() {
  loading.value = true
  try {
    const res = await listNotifications({
      type: type.value || undefined,
      unreadOnly: unreadOnly.value || undefined,
      page: query.page, size: query.size,
    })
    list.value = res.content
    total.value = res.totalElements
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

function reload() {
  query.page = 0
  load()
}

async function markOne(n: NotificationView) {
  if (n.readFlag) return
  try {
    await markNotificationRead(n.id)
    n.readFlag = true
    store.decrease(1)
  } catch { /* 拦截器已提示 */ }
}

async function open(n: NotificationView) {
  await markOne(n)
  if (n.link) {
    // link 为站内路径（SPEC §6.8），直接走前端路由
    router.push(n.link.startsWith('/') ? n.link : `/${n.link}`)
  }
}

async function doMarkAll() {
  marking.value = true
  try {
    await store.markAll()
    ElMessage.success('已全部标记为已读')
    await load()
  } catch { /* 拦截器已提示 */ } finally {
    marking.value = false
  }
}

async function remove(n: NotificationView) {
  try {
    await ElMessageBox.confirm(`确定删除通知「${n.title}」？`, '删除通知', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    await deleteNotification(n.id)
    if (!n.readFlag) store.decrease(1)
    ElMessage.success('已删除')
    await load()
  } catch { /* 拦截器已提示 */ }
}

/** SSE 提醒到达（未读数变化）时，若停留在本页则刷新列表 */
watch(
  () => store.unreadNotifications,
  (v, old) => {
    if (old !== undefined && v > old) void load()
  },
)

onMounted(load)
</script>

<style scoped>
.notif__tools {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.notif__list {
  display: flex;
  flex-direction: column;
  gap: var(--ig-sp-3);
}
.notif__row {
  display: flex;
  gap: 14px;
  padding: 16px 18px;
  align-items: flex-start;
  transition: box-shadow 0.2s, transform 0.2s;
}
.notif__row:hover {
  box-shadow: var(--ig-shadow-sm);
}
.notif__row.is-unread {
  border-left: 3px solid var(--ig-jade-500);
  background: linear-gradient(90deg, var(--ig-jade-50) 0%, var(--ig-card) 42%);
}
.notif__icon {
  width: 36px;
  height: 36px;
  border-radius: var(--ig-radius);
  display: grid;
  place-items: center;
  flex: none;
}
.icon--system { background: var(--ig-ink-100); color: var(--ig-ink-600); }
.icon--requirement { background: rgba(91, 124, 153, 0.12); color: var(--ig-info-700, #4a6b8a); }
.icon--proposal { background: rgba(217, 142, 43, 0.12); color: var(--ig-warning-700, #a15c07); }
.icon--project { background: var(--ig-jade-50); color: var(--ig-jade-600); }
.icon--payment { background: rgba(47, 158, 99, 0.12); color: var(--ig-jade-700, #2b7a4d); }
.icon--message { background: rgba(115, 102, 196, 0.12); color: #6a5acd; }
.icon--review { background: rgba(224, 168, 60, 0.16); color: #b7791f; }
.icon--admin { background: rgba(210, 84, 75, 0.10); color: var(--ig-danger-700, #9c2f2a); }
.notif__main {
  flex: 1;
  min-width: 0;
  cursor: pointer;
}
.notif__top {
  display: flex;
  align-items: center;
  gap: 10px;
}
.notif__title {
  font-size: var(--ig-fs-md);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.notif__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--ig-danger-500, #d2544b);
  flex: none;
}
.notif__content {
  margin: 6px 0 0;
  color: var(--ig-ink-500);
  font-size: var(--ig-fs-sm);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.notif__foot {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 14px;
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-xs);
}
.notif__acts {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: none;
}
@media (max-width: 767.98px) {
  .notif__row {
    padding: 14px;
  }
  .notif__icon {
    display: none;
  }
  .notif__acts {
    flex-direction: row;
  }
}
</style>
