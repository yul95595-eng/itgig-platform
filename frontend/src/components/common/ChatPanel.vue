<script setup lang="ts">
import { nextTick, ref, watch, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { listMessages, markConversationRead, sendMessage } from '@/api/chat'
import { avatarText } from '@/utils/format'
import { useNotificationStore } from '@/stores/notification'
import { useAuthStore } from '@/stores/auth'
import type { MessageView } from '@/types'

const props = defineProps<{
  conversationId: number | null
  peerName?: string
}>()

const notif = useNotificationStore()
const auth = useAuthStore()

const messages = ref<MessageView[]>([])
const loading = ref(false)
const sending = ref(false)
const draft = ref('')
const oldestId = ref<number | undefined>(undefined)
const hasMore = ref(false)
const scroller = ref<HTMLElement>()

async function scrollToBottom() {
  await nextTick()
  const el = scroller.value
  if (el) el.scrollTop = el.scrollHeight
}

async function load(appendOlder = false) {
  if (!props.conversationId) {
    messages.value = []
    return
  }
  loading.value = true
  try {
    const list = await listMessages(props.conversationId, { size: 40, before: appendOlder ? oldestId.value : undefined })
    // 后端返回倒序（最新在前）？统一按 createdAt 升序展示
    const asc = [...list].sort((a, b) => a.id - b.id)
    if (appendOlder) {
      messages.value = [...asc, ...messages.value]
    } else {
      messages.value = asc
    }
    if (list.length) {
      oldestId.value = Math.min(...list.map((m) => m.id))
      hasMore.value = list.length >= 40
    }
    if (!appendOlder) {
      const unread = messages.value.filter((m) => !m.isRead && !m.mine).length
      if (unread > 0) {
        await markConversationRead(props.conversationId)
        void notif.refreshMessageUnread()
      }
      await scrollToBottom()
    }
  } catch {
    /* 拦截器提示 */
  } finally {
    loading.value = false
  }
}

async function send() {
  const text = draft.value.trim()
  if (!text || !props.conversationId) return
  sending.value = true
  try {
    const created = await sendMessage(props.conversationId, { content: text })
    messages.value.push(created)
    draft.value = ''
    await scrollToBottom()
  } catch {
    /* 拦截器提示 */
  } finally {
    sending.value = false
  }
}

watch(() => props.conversationId, () => load(false))
watch(() => notif.messageTick, () => {
  if (props.conversationId) load(false)
})
onMounted(() => load(false))
</script>

<template>
  <div class="ig-chat">
    <div class="ig-chat__log" ref="scroller">
      <div v-if="!conversationId" class="ig-chat__blank">
        <el-icon :size="30"><ChatDotRound /></el-icon>
        <p>选择左侧会话开始沟通</p>
      </div>
      <template v-else>
        <div v-if="hasMore" class="ig-chat__more">
          <el-button text size="small" :loading="loading" @click="load(true)">加载更早消息</el-button>
        </div>
        <div
          v-for="m in messages"
          :key="m.id"
          class="ig-msg"
          :class="{ 'is-mine': m.mine }"
        >
          <span class="ig-avatar is-sm" aria-hidden="true">
            <img v-if="m.senderAvatar" :src="m.senderAvatar" :alt="m.senderName" />
            <template v-else>{{ avatarText(m.senderName) }}</template>
          </span>
          <div class="ig-msg__body">
            <div class="ig-msg__meta">
              <span class="ig-msg__name">{{ m.mine ? '我' : m.senderName }}</span>
              <span class="ig-msg__time">{{ m.createdAt }}</span>
            </div>
            <div class="ig-msg__bubble">{{ m.content }}</div>
            <div v-if="m.fileUrls && m.fileUrls.length" class="ig-msg__files">
              <a v-for="(f, i) in m.fileUrls" :key="i" :href="f" target="_blank" rel="noopener">
                <el-icon><Document /></el-icon>{{ decodeURIComponent(f.split('/').pop() || '附件') }}
              </a>
            </div>
          </div>
        </div>
        <div v-if="!loading && messages.length === 0" class="ig-chat__empty">还没有消息，发送第一条打个招呼吧</div>
      </template>
    </div>

    <div class="ig-chat__input">
      <el-input
        v-model="draft"
        type="textarea"
        :rows="2"
        resize="none"
        :disabled="!conversationId"
        placeholder="输入消息，Enter 发送 / Shift+Enter 换行"
        @keydown.enter.exact.prevent="send"
      />
      <div class="ig-chat__actions">
        <span class="ig-chat__peer ig-text-muted">{{ peerName || '' }}</span>
        <el-button type="primary" :loading="sending" :disabled="!conversationId || !draft.trim()" @click="send">
          <el-icon style="margin-right:4px"><Promotion /></el-icon>发送
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.ig-chat {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}
.ig-chat__log {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--ig-sp-4);
  display: flex;
  flex-direction: column;
  gap: var(--ig-sp-4);
}
.ig-chat__blank,
.ig-chat__empty {
  margin: auto;
  text-align: center;
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
}
.ig-chat__blank p { margin-top: var(--ig-sp-2); }
.ig-chat__more { text-align: center; }
.ig-msg {
  display: flex;
  gap: var(--ig-sp-2);
  max-width: 78%;
  align-self: flex-start;
}
.ig-msg.is-mine {
  align-self: flex-end;
  flex-direction: row-reverse;
}
.ig-msg.is-mine .ig-avatar {
  background: linear-gradient(135deg, var(--ig-info-500), var(--ig-info-700));
}
.ig-msg__body {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.ig-msg.is-mine .ig-msg__body { align-items: flex-end; }
.ig-msg__meta {
  display: flex;
  gap: var(--ig-sp-2);
  align-items: baseline;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.ig-msg__name { font-weight: 600; color: var(--ig-ink-600); }
.ig-msg__bubble {
  background: var(--ig-card-alt);
  border: 1px solid var(--ig-ink-100);
  color: var(--ig-ink-800);
  padding: var(--ig-sp-2) var(--ig-sp-3);
  border-radius: var(--ig-radius-lg);
  border-top-left-radius: 3px;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.5;
  font-size: var(--ig-fs-base);
}
.ig-msg.is-mine .ig-msg__bubble {
  background: var(--ig-jade-500);
  border-color: var(--ig-jade-500);
  color: #fff;
  border-top-left-radius: var(--ig-radius-lg);
  border-top-right-radius: 3px;
}
.ig-msg__files {
  display: flex;
  flex-wrap: wrap;
  gap: var(--ig-sp-2);
  margin-top: 2px;
}
.ig-msg__files a {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--ig-fs-xs);
  background: var(--ig-jade-50);
  color: var(--ig-jade-700);
  padding: 3px 8px;
  border-radius: var(--ig-radius-sm);
}
.ig-chat__input {
  border-top: 1px solid var(--ig-ink-100);
  padding: var(--ig-sp-3) var(--ig-sp-4);
  background: var(--ig-card);
}
.ig-chat__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: var(--ig-sp-2);
}
.ig-chat__peer { font-size: var(--ig-fs-xs); }
</style>
