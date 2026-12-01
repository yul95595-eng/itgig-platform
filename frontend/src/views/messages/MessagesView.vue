<template>
  <div class="ig-page messages">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">消息中心</h1>
      <p class="ig-page-head__sub">围绕需求与项目的即时沟通；新消息会通过实时推送提醒你。</p>
    </div>

    <div class="messages__shell ig-card" :class="{ 'show-chat': mobileChatOpen }">
      <!-- 会话列表 -->
      <aside class="messages__list">
        <div class="mlist__head">
          <span class="mlist__count" v-if="!loading && convs.length">共 {{ convs.length }} 个会话</span>
          <el-button link type="primary" size="small" :icon="Refresh" @click="load">刷新</el-button>
        </div>

        <div v-if="loading" class="mlist__skeleton">
          <el-skeleton v-for="i in 6" :key="i" animated :rows="2" style="padding: 14px 16px" />
        </div>

        <div v-else-if="!convs.length" class="mlist__empty">
          <EmptyState
            text="还没有会话"
            hint="在需求详情或项目工作台点击「联系 / 沟通」即可发起会话。"
            icon="ChatDotRound"
          >
            <template #action>
              <el-button type="primary" round @click="router.push('/requirements')">去需求大厅看看</el-button>
            </template>
          </EmptyState>
        </div>

        <el-scrollbar v-else class="mlist__scroll">
          <button
            v-for="c in convs" :key="c.id"
            class="conv" :class="{ 'conv--active': c.id === activeId }"
            @click="select(c)"
          >
            <span class="ig-avatar is-sm conv__avatar">
              <img v-if="c.peer.avatarUrl" :src="c.peer.avatarUrl" :alt="c.peer.nickname" />
              <template v-else>{{ avatarText(c.peer.nickname) }}</template>
            </span>
            <span class="conv__body">
              <span class="conv__top">
                <b class="conv__name ig-ellipsis">{{ c.peer.nickname }}</b>
                <span class="conv__time">{{ shortTime(c.lastMessageAt) }}</span>
              </span>
              <span class="conv__ref ig-ellipsis">
                <el-tag size="small" effect="plain" round>{{ c.conversationTypeLabel || (c.conversationType === 'PROJECT' ? '项目' : '需求') }}</el-tag>
                <span class="ig-ellipsis">{{ c.refTitle }}</span>
              </span>
              <span class="conv__last ig-ellipsis">{{ c.lastMessage || '（暂无消息）' }}</span>
            </span>
            <el-badge v-if="c.unreadCount" :value="c.unreadCount" :max="99" class="conv__badge" />
          </button>
        </el-scrollbar>
      </aside>

      <!-- 聊天面板 -->
      <section class="messages__chat">
        <div class="mchat__bar">
          <el-button v-if="activeConv" link class="mchat__back" :icon="ArrowLeft" @click="backToList">返回</el-button>
          <template v-if="activeConv">
            <b class="mchat__peer">{{ activeConv.peer.nickname }}</b>
            <el-tag size="small" effect="plain">{{ activeConv.conversationTypeLabel || (activeConv.conversationType === 'PROJECT' ? '项目会话' : '需求会话') }}</el-tag>
            <el-button
              link type="primary" class="mchat__goto"
              @click="router.push(activeConv.conversationType === 'PROJECT' ? `/projects/${activeConv.refId}` : `/requirements/${activeConv.refId}`)"
            >
              {{ activeConv.conversationType === 'PROJECT' ? '进入项目' : '查看需求' }}
            </el-button>
          </template>
          <span v-else class="mchat__peer dim">未选择会话</span>
        </div>
        <div class="mchat__panel">
          <ChatPanel :conversation-id="activeId" :peer-name="activeConv?.peer?.nickname" />
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Refresh } from '@element-plus/icons-vue'
import { listConversations } from '@/api/chat'
import { useNotificationStore } from '@/stores/notification'
import { avatarText, fromNow } from '@/utils/format'
import ChatPanel from '@/components/common/ChatPanel.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import type { ConversationView } from '@/types'

const route = useRoute()
const router = useRouter()
const notif = useNotificationStore()

const convs = ref<ConversationView[]>([])
const loading = ref(true)
const activeId = ref<number | null>(Number(route.params.id) || null)
const mobileChatOpen = ref(!!activeId.value)

const activeConv = computed(() => convs.value.find((c) => c.id === activeId.value) ?? null)

function shortTime(v: string | null): string {
  return v ? fromNow(v) : ''
}

async function load() {
  loading.value = true
  try {
    convs.value = await listConversations()
    // 深链进入但会话列表中不存在该 id（异常 id）：回退为未选择
    if (activeId.value && !convs.value.some((c) => c.id === activeId.value)) {
      const guess = Number(route.params.id)
      if (!guess) activeId.value = null
    }
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function select(c: ConversationView) {
  activeId.value = c.id
  mobileChatOpen.value = true
  if (c.unreadCount) {
    c.unreadCount = 0
    void notif.refreshMessageUnread()
  }
  if (String(route.params.id ?? '') !== String(c.id)) {
    router.replace(`/chat/${c.id}`)
  }
}

function backToList() {
  mobileChatOpen.value = false
  if (route.params.id) router.replace('/messages')
}

watch(
  () => route.params.id,
  (v) => {
    const id = Number(v) || null
    if (id && id !== activeId.value) {
      activeId.value = id
      mobileChatOpen.value = true
    }
  },
)

/** 收到 SSE 消息提醒时刷新会话列表顺序与未读 */
const stopTick = watch(
  () => notif.messageTick,
  () => {
    if (!loading.value) void load()
  },
)

onMounted(async () => {
  await load()
  if (activeId.value) {
    const c = convs.value.find((x) => x.id === activeId.value)
    if (c?.unreadCount) {
      c.unreadCount = 0
      void notif.refreshMessageUnread()
    }
  }
})

onUnmounted(() => stopTick())
</script>

<style scoped>
.messages__shell {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  height: calc(100vh - var(--ig-header-h) - 170px);
  min-height: 520px;
  padding: 0;
  overflow: hidden;
}
.messages__list {
  border-right: 1px solid var(--ig-ink-100);
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--ig-card-alt);
}
.mlist__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--ig-ink-100);
  background: var(--ig-card);
}
.mlist__count {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.mlist__skeleton {
  padding: 4px 0;
}
.mlist__empty {
  flex: 1;
  display: grid;
  place-items: center;
  padding: 30px 10px;
}
.mlist__scroll {
  flex: 1;
  min-height: 0;
}
.conv {
  position: relative;
  display: flex;
  gap: 10px;
  width: 100%;
  text-align: left;
  padding: 13px 16px;
  border: none;
  border-bottom: 1px solid var(--ig-ink-100);
  background: transparent;
  cursor: pointer;
  transition: background 0.18s;
  font: inherit;
  color: inherit;
}
.conv:hover {
  background: var(--ig-jade-50);
}
.conv--active {
  background: var(--ig-card);
  box-shadow: inset 3px 0 0 var(--ig-jade-500);
}
.conv__avatar {
  flex: none;
}
.conv__body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.conv__top {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  align-items: baseline;
}
.conv__name {
  font-size: var(--ig-fs-sm);
  min-width: 0;
}
.conv__time {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
  flex: none;
}
.conv__ref {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-500);
}
.conv__last {
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.conv__badge {
  position: absolute;
  right: 14px;
  bottom: 14px;
  transform: translate(0, 0);
}
.conv__badge :deep(.el-badge__content) {
  border: none;
}
.messages__chat {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.mchat__bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 18px;
  border-bottom: 1px solid var(--ig-ink-100);
}
.mchat__peer {
  font-size: var(--ig-fs-md);
}
.mchat__goto {
  margin-left: auto;
}
.mchat__back {
  display: none;
}
.mchat__panel {
  flex: 1;
  min-height: 0;
}
.dim {
  color: var(--ig-ink-400);
  font-weight: 400;
}
@media (max-width: 1199.98px) {
  .messages__shell {
    grid-template-columns: 300px minmax(0, 1fr);
  }
}
@media (max-width: 767.98px) {
  .messages__shell {
    grid-template-columns: 1fr;
    height: calc(100vh - var(--ig-header-h) - 120px);
    min-height: 440px;
  }
  .messages__list {
    border-right: none;
  }
  .messages__shell:not(.show-chat) .messages__chat {
    display: none;
  }
  .messages__shell.show-chat .messages__list {
    display: none;
  }
  .mchat__back {
    display: inline-flex;
  }
}
</style>
