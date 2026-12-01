<template>
  <div class="ig-page profile">
    <div class="ig-page-head">
      <h1 class="ig-page-head__title">个人中心</h1>
      <p class="ig-page-head__sub">完善资料可提升资料完整度与投标中标率；实名认证是投标与提现的前提。</p>
    </div>

    <!-- 概览卡 -->
    <div class="ig-card profile__hero" v-if="u">
      <div class="hero__avatar">
        <el-upload
          :show-file-list="false" :http-request="uploadAvatar" action="#" accept="image/*"
        >
          <div class="avatar-wrap" title="点击更换头像">
            <span class="ig-avatar is-xl">
              <img v-if="u.avatarUrl" :src="u.avatarUrl" :alt="u.nickname" />
              <template v-else>{{ avatarText(u.nickname) }}</template>
            </span>
            <span class="avatar-wrap__mask" :class="{ 'is-loading': avatarUploading }">
              <el-icon v-if="!avatarUploading"><Camera /></el-icon>
              <el-icon v-else class="spin"><Loading /></el-icon>
              <em>{{ avatarUploading ? '上传中' : '换头像' }}</em>
            </span>
          </div>
        </el-upload>
      </div>

      <div class="hero__info">
        <div class="hero__line1">
          <b class="hero__nick">{{ u.nickname }}</b>
          <LevelBadge :level="u.level" :name="u.levelName" />
          <StatusTag
            :label="REALNAME_STATUS_LABELS[u.realnameStatus]"
            :type="realnameStatusTag(u.realnameStatus)" dot
          />
        </div>
        <div class="hero__line2">
          <span class="ig-role-chip ig-role-chip--client" v-if="u.roles.includes('CLIENT')">需求方</span>
          <span class="ig-role-chip ig-role-chip--dev" v-if="u.roles.includes('DEVELOPER')">接单方</span>
          <span class="dim">@{{ u.username }}</span>
          <span class="dim">{{ u.email }}</span>
        </div>
        <div class="hero__line3 dim">
          加入时间 {{ formatDate(u.createdAt) }} · 完单 {{ u.completedProjects }} · 累计收入 {{ formatPoints(u.totalEarned) }}
        </div>
      </div>

      <div class="hero__complete">
        <el-progress
          type="dashboard" :width="96" :stroke-width="9"
          :percentage="u.profileCompleteness"
          :color="[{ color: '#D85E3A', percentage: 40 }, { color: '#DEA83C', percentage: 70 }, { color: '#2F9E63', percentage: 100 }]"
        >
          <template #default="{ percentage }">
            <div class="ring__pct">{{ percentage }}%</div>
            <div class="ring__label">资料完整度</div>
          </template>
        </el-progress>
      </div>
    </div>

    <div class="profile__grid">
      <!-- 基本资料 -->
      <el-card class="ig-card" shadow="never">
        <template #header><span class="ig-section-title" style="margin: 0">基本资料</span></template>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" v-if="u">
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="form.nickname" maxlength="24" show-word-limit placeholder="展示给其他用户的名字" />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="form.phone" maxlength="11" placeholder="选填，用于接单沟通" />
          </el-form-item>
          <el-form-item label="所在城市">
            <el-input v-model="form.city" maxlength="24" placeholder="选填，如：杭州" />
          </el-form-item>
          <el-form-item label="从业年限">
            <el-input-number v-model="form.yearsOfExperience" :min="0" :max="40" controls-position="right" />
            <span class="dim" style="margin-left: 10px">年（开发者展示用）</span>
          </el-form-item>
          <el-form-item label="技能标签">
            <el-select
              v-model="form.skills" multiple filterable allow-create default-first-option
              placeholder="选择或输入技能，投标与主页展示" style="width: 100%"
            >
              <el-option v-for="s in SKILL_PRESETS" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item label="个人简介">
            <el-input
              v-model="form.bio" type="textarea" :rows="4" maxlength="300" show-word-limit
              placeholder="介绍你的技术栈、擅长领域与合作风格（开发者建议写清代表作）"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
            <el-button @click="resetForm">重置</el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <!-- 实名认证 -->
      <el-card class="ig-card" shadow="never">
        <template #header>
          <div class="ig-flex-between">
            <span class="ig-section-title" style="margin: 0">实名认证</span>
            <StatusTag
              v-if="u"
              :label="REALNAME_STATUS_LABELS[u.realnameStatus]"
              :type="realnameStatusTag(u.realnameStatus)" size="small" dot
            />
          </div>
        </template>

        <template v-if="u">
          <el-alert
            v-if="u.realnameStatus === 'VERIFIED'" type="success" show-icon :closable="false"
            title="实名认证已通过"
            description="你可以正常投标与提现；证件信息已加密留存，仅平台审核员可见。"
          />

          <el-alert
            v-else-if="u.realnameStatus === 'PENDING'" type="warning" show-icon :closable="false"
            title="认证资料审核中"
            description="管理员将在 1 个工作日内完成审核，期间不可重复提交。审核结果会以站内通知告知。"
          />

          <el-alert
            v-else-if="u.realnameStatus === 'REJECTED'" type="error" show-icon :closable="false"
            title="上次认证被驳回"
            description="请核对姓名与证件号后重新提交；如反复失败请联系平台管理员。"
          />

          <el-alert
            v-else type="info" show-icon :closable="false" style="margin-bottom: 16px"
            title="尚未实名认证"
            description="按平台规则：开发者投标、双方提现前都必须完成实名认证。"
          />

          <el-form
            v-if="u.realnameStatus !== 'VERIFIED' && u.realnameStatus !== 'PENDING'"
            ref="rnFormRef" :model="rnForm" :rules="rnRules" label-width="96px" style="margin-top: 18px"
          >
            <el-form-item label="真实姓名" prop="realName">
              <el-input v-model="rnForm.realName" maxlength="20" placeholder="与身份证完全一致" />
            </el-form-item>
            <el-form-item label="身份证号" prop="idCardNo">
              <el-input v-model="rnForm.idCardNo" maxlength="18" placeholder="18 位身份证号" show-password />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="rnSaving" @click="submitRn">提交认证</el-button>
              <span class="dim rn-privacy">信息仅用于平台资质审核，不会对外展示。</span>
            </el-form-item>
          </el-form>

          <ul v-if="u.realnameStatus !== 'VERIFIED'" class="rn-steps dim">
            <li><b>1.</b> 填写真实姓名与身份证号</li>
            <li><b>2.</b> 等待管理员后台核验</li>
            <li><b>3.</b> 通过后解锁投标 / 提现能力</li>
          </ul>
        </template>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules, type UploadRequestOptions } from 'element-plus'
import { submitRealname, updateProfile } from '@/api/users'
import { uploadFile } from '@/api/files'
import { useAuthStore } from '@/stores/auth'
import { REALNAME_STATUS_LABELS, realnameStatusTag } from '@/utils/labels'
import { avatarText, formatDate, formatPoints } from '@/utils/format'
import LevelBadge from '@/components/common/LevelBadge.vue'
import StatusTag from '@/components/common/StatusTag.vue'

const auth = useAuthStore()
const u = computed(() => auth.user)

const SKILL_PRESETS = [
  'Vue', 'React', 'TypeScript', 'Node.js', 'Java', 'Spring Boot', 'Python', 'Go',
  '微信小程序', 'Android', 'iOS', 'Flutter', 'MySQL', 'Redis', 'PostgreSQL',
  'UI 设计', '平面设计', '爬虫', '数据分析', '机器学习', '运维部署', 'Docker',
]

const formRef = ref<FormInstance>()
const saving = ref(false)
const avatarUploading = ref(false)

const form = reactive({
  nickname: '',
  phone: '',
  city: '',
  bio: '',
  skills: [] as string[],
  yearsOfExperience: undefined as number | undefined,
})

const rules: FormRules = {
  nickname: [
    { required: true, message: '请填写昵称', trigger: 'blur' },
    { min: 2, max: 24, message: '昵称 2–24 个字符', trigger: 'blur' },
  ],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
}

function fillFromUser() {
  const x = auth.user
  if (!x) return
  form.nickname = x.nickname ?? ''
  form.phone = x.phone ?? ''
  form.city = x.city ?? ''
  form.bio = x.bio ?? ''
  form.skills = [...(x.skills ?? [])]
  form.yearsOfExperience = x.yearsOfExperience ?? undefined
}

function resetForm() {
  fillFromUser()
  formRef.value?.clearValidate()
}

async function save() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    const res = await updateProfile({
      nickname: form.nickname.trim(),
      phone: form.phone.trim() || undefined,
      city: form.city.trim() || undefined,
      bio: form.bio.trim() || undefined,
      skills: form.skills.filter(Boolean),
      yearsOfExperience: form.yearsOfExperience ?? undefined,
    })
    auth.patchUser(res)
    ElMessage.success('资料已保存')
  } catch {
    /* 拦截器已提示 */
  } finally {
    saving.value = false
  }
}

async function uploadAvatar(opt: UploadRequestOptions) {
  avatarUploading.value = true
  try {
    const file = await uploadFile(opt.file as File)
    const res = await updateProfile({ avatarUrl: file.url })
    auth.patchUser(res)
    ElMessage.success('头像已更新')
  } catch {
    /* 拦截器已提示 */
  } finally {
    avatarUploading.value = false
  }
}

/* ---- 实名认证 ---- */
const rnFormRef = ref<FormInstance>()
const rnSaving = ref(false)
const rnForm = reactive({ realName: '', idCardNo: '' })

const rnRules: FormRules = {
  realName: [
    { required: true, message: '请填写真实姓名', trigger: 'blur' },
    { min: 2, max: 20, message: '姓名长度 2–20 个字符', trigger: 'blur' },
  ],
  idCardNo: [
    { required: true, message: '请填写身份证号', trigger: 'blur' },
    { pattern: /^\d{17}[\dXx]$/, message: '身份证号应为 18 位（末位可为 X）', trigger: 'blur' },
  ],
}

async function submitRn() {
  const ok = await rnFormRef.value?.validate().catch(() => false)
  if (!ok) return
  rnSaving.value = true
  try {
    const res = await submitRealname({ realName: rnForm.realName.trim(), idCardNo: rnForm.idCardNo.trim().toUpperCase() })
    auth.patchUser(res)
    ElMessage.success('认证资料已提交，等待管理员审核')
    void auth.fetchMe().catch(() => undefined)
  } catch {
    /* 拦截器已提示（如 PENDING 重复提交） */
  } finally {
    rnSaving.value = false
  }
}

onMounted(async () => {
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch { /* 拦截器已提示 */ }
  }
  fillFromUser()
})
</script>

<style scoped>
.profile__hero {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: var(--ig-sp-5);
  align-items: center;
  padding: 26px 30px;
  margin-bottom: var(--ig-sp-4);
}
.avatar-wrap {
  position: relative;
  display: inline-block;
  border-radius: 50%;
  overflow: hidden;
  cursor: pointer;
}
.avatar-wrap__mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 42, 30, 0.55);
  color: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  opacity: 0;
  transition: opacity 0.22s;
  font-size: var(--ig-fs-xs);
}
.avatar-wrap__mask em {
  font-style: normal;
}
.avatar-wrap:hover .avatar-wrap__mask {
  opacity: 1;
}
.spin {
  animation: rot 1s linear infinite;
}
@keyframes rot {
  to { transform: rotate(360deg); }
}
.hero__line1 {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.hero__nick {
  font-size: var(--ig-fs-xl);
}
.hero__line2 {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: var(--ig-fs-sm);
}
.hero__line3 {
  margin-top: 8px;
  font-size: var(--ig-fs-sm);
}
.dim {
  color: var(--ig-ink-400);
}
.ring__pct {
  font-size: 20px;
  font-weight: 800;
  color: var(--ig-jade-600);
}
.ring__label {
  font-size: 12px;
  color: var(--ig-ink-400);
  margin-top: 2px;
}
.profile__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr);
  gap: var(--ig-sp-4);
  align-items: start;
}
.profile__grid :deep(.el-card__header) {
  padding: 16px 22px;
  border-bottom: 1px solid var(--ig-ink-100);
}
.profile__grid :deep(.el-card__body) {
  padding: 22px;
}
.rn-privacy {
  font-size: var(--ig-fs-xs);
}
.rn-steps {
  margin: 18px 0 0;
  padding: 14px 16px;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: var(--ig-fs-sm);
  background: var(--ig-ink-50);
  border-radius: var(--ig-radius);
}
.rn-steps b {
  color: var(--ig-jade-600);
  margin-right: 4px;
}
@media (max-width: 1199.98px) {
  .profile__grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 767.98px) {
  .profile__hero {
    grid-template-columns: 1fr;
    justify-items: center;
    text-align: center;
    padding: 20px;
  }
  .hero__line1, .hero__line2 {
    justify-content: center;
  }
}
</style>
