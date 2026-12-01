<template>
  <div class="ig-page settings">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">账号设置</h1>
      <p class="ig-page-head__sub">身份切换、登录安全与账号状态管理。</p>
    </div>

    <div class="settings__grid">
      <!-- 身份切换 -->
      <el-card class="ig-card" shadow="never">
        <template #header><span class="ig-section-title" style="margin: 0">交易身份</span></template>
        <p class="sec-desc dim">
          你的账号绑定了多个角色时，可切换当前操作身份。顶栏与侧栏菜单会跟随身份变化。
        </p>
        <el-radio-group v-model="identityPick" size="large" @change="onIdentity">
          <el-radio-button v-if="auth.isClient" value="CLIENT">
            <el-icon><Sell /></el-icon>&nbsp;需求方（发包）
          </el-radio-button>
          <el-radio-button v-if="auth.isDeveloper" value="DEVELOPER">
            <el-icon><Suitcase /></el-icon>&nbsp;开发者（接单）
          </el-radio-button>
        </el-radio-group>
        <p v-if="!auth.isClient && !auth.isDeveloper" class="dim" style="margin: 0">
          当前账号仅具备管理员角色，无需切换交易身份。
        </p>
        <el-descriptions v-if="auth.user" :column="1" border class="sec-desc-table">
          <el-descriptions-item label="拥有角色">
            <el-tag
              v-for="r in auth.roles" :key="r" size="small" effect="plain" style="margin-right: 6px"
            >{{ ROLE_LABELS[r] }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="当前身份">
            <b>{{ auth.effectiveIdentity === 'DEVELOPER' ? '开发者（接单）' : '需求方（发包）' }}</b>
          </el-descriptions-item>
        </el-descriptions>
      </el-card>

      <!-- 账号状态 -->
      <el-card class="ig-card" shadow="never">
        <template #header><span class="ig-section-title" style="margin: 0">账号状态</span></template>
        <el-descriptions v-if="auth.user" :column="1" border>
          <el-descriptions-item label="账号状态">
            <StatusTag
              :label="ACCOUNT_STATUS_LABELS[auth.user.accountStatus]"
              :type="accountStatusTag(auth.user.accountStatus)" dot
            />
          </el-descriptions-item>
          <el-descriptions-item label="实名认证">
            <StatusTag
              :label="REALNAME_STATUS_LABELS[auth.user.realnameStatus]"
              :type="realnameStatusTag(auth.user.realnameStatus)" dot
            />
            <el-button link type="primary" size="small" @click="router.push('/profile')">
              {{ auth.user.realnameStatus === 'VERIFIED' ? '查看资料' : '去认证' }}
            </el-button>
          </el-descriptions-item>
          <el-descriptions-item label="登录邮箱">{{ auth.user.email }}</el-descriptions-item>
          <el-descriptions-item label="注册时间">{{ formatDate(auth.user.createdAt) }}</el-descriptions-item>
        </el-descriptions>
        <el-alert
          v-if="auth.user && auth.user.accountStatus !== 'ACTIVE'"
          type="error" show-icon :closable="false" style="margin-top: 14px"
          title="账号状态异常"
          description="账号被冻结或封禁期间无法交易，请联系平台管理员申诉。"
        />
      </el-card>

      <!-- 修改密码 -->
      <el-card class="ig-card" shadow="never">
        <template #header><span class="ig-section-title" style="margin: 0">修改密码</span></template>
        <el-form ref="pwdRef" :model="pwd" :rules="pwdRules" label-width="110px">
          <el-form-item label="当前密码" prop="oldPassword">
            <el-input v-model="pwd.oldPassword" type="password" show-password autocomplete="current-password" placeholder="请输入当前登录密码" />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="pwd.newPassword" type="password" show-password autocomplete="new-password" placeholder="6–20 位，建议字母加数字组合" />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirm">
            <el-input v-model="pwd.confirm" type="password" show-password autocomplete="new-password" placeholder="再次输入新密码" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="pwdSaving" @click="doChangePwd">修改密码</el-button>
            <span class="dim" style="margin-left: 12px">修改成功后需要重新登录</span>
          </el-form-item>
        </el-form>
      </el-card>

      <!-- 会话与退出 -->
      <el-card class="ig-card" shadow="never">
        <template #header><span class="ig-section-title" style="margin: 0">登录会话</span></template>
        <div class="sec-session">
          <div>
            <b>实时通知通道</b>
            <p class="dim" style="margin: 4px 0 0; font-size: var(--ig-fs-sm)">
              SSE 状态：<el-tag size="small" :type="store.connected ? 'success' : 'info'">{{ store.connected ? '已连接' : '轮询兜底' }}</el-tag>
            </p>
          </div>
          <el-button @click="store.refreshAll()">立即同步未读</el-button>
        </div>
        <el-divider />
        <div class="sec-session">
          <div>
            <b>退出登录</b>
            <p class="dim" style="margin: 4px 0 0; font-size: var(--ig-fs-sm)">清除本机令牌并返回登录页。</p>
          </div>
          <el-button type="danger" plain @click="doLogout">
            <el-icon><SwitchButton /></el-icon>&nbsp;退出登录
          </el-button>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { changePassword } from '@/api/users'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'
import {
  ACCOUNT_STATUS_LABELS, REALNAME_STATUS_LABELS, ROLE_LABELS,
  accountStatusTag, realnameStatusTag,
} from '@/utils/labels'
import { formatDate } from '@/utils/format'
import StatusTag from '@/components/common/StatusTag.vue'
import type { Identity } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const store = useNotificationStore()

const identityPick = ref<Identity>(auth.effectiveIdentity)
const onIdentity = (v: Identity | string | number | boolean | undefined) => {
  auth.switchIdentity(v as Identity)
  ElMessage.success(
    auth.effectiveIdentity === 'DEVELOPER'
      ? '已切换为「开发者」身份：可去投标、管理接单项目'
      : '已切换为「需求方」身份：可发布需求、挑选投标',
  )
}

/* 修改密码 */
const pwdRef = ref<FormInstance>()
const pwdSaving = ref(false)
const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })

const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6–20 位', trigger: 'blur' },
  ],
  confirm: [{
    validator: (_r, v: string, cb) => (v === pwd.newPassword ? cb() : cb(new Error('两次输入的新密码不一致'))),
    trigger: 'blur',
  }],
}

async function doChangePwd() {
  const ok = await pwdRef.value?.validate().catch(() => false)
  if (!ok) return
  pwdSaving.value = true
  try {
    await changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改，请使用新密码重新登录')
    await auth.logout()
    store.stop()
    router.push('/login')
  } catch {
    /* 拦截器已提示（旧密码错误等） */
  } finally {
    pwdSaving.value = false
  }
}

async function doLogout() {
  await auth.logout()
  store.stop()
  router.push('/login')
}

const ready = computed(() => !!auth.user)

onMounted(() => {
  if (!ready.value) void auth.fetchMe().catch(() => undefined)
})
</script>

<style scoped>
.settings__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--ig-sp-4);
  align-items: start;
}
.settings__grid :deep(.el-card__header) {
  padding: 16px 22px;
  border-bottom: 1px solid var(--ig-ink-100);
}
.sec-desc {
  margin: 0 0 14px;
  font-size: var(--ig-fs-sm);
  line-height: 1.6;
}
.sec-desc-table {
  margin-top: 18px;
}
.sec-session {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.dim {
  color: var(--ig-ink-400);
}
@media (max-width: 1199.98px) {
  .settings__grid {
    grid-template-columns: 1fr;
  }
}
</style>
