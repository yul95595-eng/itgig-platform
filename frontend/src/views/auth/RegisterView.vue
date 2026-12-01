<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import type { Role } from '@/types'

const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)

const form = reactive({
  username: '',
  email: '',
  password: '',
  confirm: '',
  nickname: '',
  roles: ['CLIENT'] as Role[],
  phone: '',
  city: '',
  skillsInput: [] as string[],
})

const wantsDeveloper = computed(() => form.roles.includes('DEVELOPER'))

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '3–20 个字符', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: '仅支持字母、数字、下划线', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '6–32 位', trigger: 'blur' },
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_r, v, cb) => (v === form.password ? cb() : cb(new Error('两次输入的密码不一致'))),
      trigger: 'blur',
    },
  ],
  roles: [{
    validator: (_r, v: Role[], cb) => (v && v.length ? cb() : cb(new Error('至少选择一种身份'))),
    trigger: 'change',
  }],
}

async function submit() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  try {
    await auth.register({
      username: form.username.trim(),
      email: form.email.trim(),
      password: form.password,
      nickname: form.nickname.trim() || undefined,
      roles: form.roles,
      phone: form.phone.trim() || undefined,
      city: form.city.trim() || undefined,
      skills: wantsDeveloper.value && form.skillsInput.length ? form.skillsInput : undefined,
    })
    ElMessage.success('注册成功，已自动登录')
    router.replace('/')
  } catch {
    /* 拦截器已提示（用户名/邮箱重复等） */
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="ig-auth">
    <aside class="ig-auth__brand">
      <div class="ig-auth__brand-inner">
        <div class="ig-auth__logo">
          <span class="ig-logo__mark">
            <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true">
              <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Zm0 2.3 6.6 3.7-6.6 3.7-6.6-3.7L12 4.3ZM5 9.2l6 3.4v6.6l-6-3.3V9.2Zm14 0v6.7l-6 3.3v-6.6l6-3.4Z" fill="currentColor" />
            </svg>
          </span>
          <span>ITGig <b>智接</b></span>
        </div>
        <h1 class="ig-auth__slogan">一个账号<br />两种身份，自由切换</h1>
        <p class="ig-auth__desc">
          注册即可同时选择「需求方」与「接单方」身份：既能发布 IT 外包需求，也能投标接单赚取收益。
        </p>
        <ul class="ig-auth__feats">
          <li><el-icon><Briefcase /></el-icon> 需求方：发布需求、审阅投标、托管付款、验收结算</li>
          <li><el-icon><Tools /></el-icon> 接单方：浏览大厅、实名认证后投标、交付获酬</li>
          <li><el-icon><Trophy /></el-icon> 成长体系：完成项目累积成长值，解锁费率优惠</li>
        </ul>
      </div>
      <div class="ig-auth__grid" aria-hidden="true" />
    </aside>

    <section class="ig-auth__panel">
      <div class="ig-auth__card ig-auth__card--wide">
        <h2 class="ig-auth__title">创建账号</h2>
        <p class="ig-auth__sub">
          已有账号？<RouterLink to="/login" class="ig-auth__link">直接登录</RouterLink>
        </p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
          <div class="ig-reg-grid">
            <el-form-item label="用户名 *" prop="username">
              <el-input v-model="form.username" placeholder="字母/数字/下划线，3–20 位" clearable />
            </el-form-item>
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="form.nickname" placeholder="展示名称，可留空" clearable />
            </el-form-item>
          </div>

          <el-form-item label="邮箱 *" prop="email">
            <el-input v-model="form.email" placeholder="用于接收平台通知" clearable />
          </el-form-item>

          <div class="ig-reg-grid">
            <el-form-item label="密码 *" prop="password">
              <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" />
            </el-form-item>
            <el-form-item label="确认密码 *" prop="confirm">
              <el-input v-model="form.confirm" type="password" show-password placeholder="再次输入密码" @keyup.enter="submit" />
            </el-form-item>
          </div>

          <el-form-item label="注册身份 *" prop="roles">
            <el-checkbox-group v-model="form.roles" class="ig-reg-roles">
              <el-checkbox value="CLIENT" border class="ig-reg-role">
                <span class="ig-reg-role__t"><el-icon><Briefcase /></el-icon>需求方</span>
                <small>发布 IT 外包需求</small>
              </el-checkbox>
              <el-checkbox value="DEVELOPER" border class="ig-reg-role">
                <span class="ig-reg-role__t"><el-icon><Tools /></el-icon>接单方</span>
                <small>投标接单（需实名）</small>
              </el-checkbox>
            </el-checkbox-group>
          </el-form-item>

          <div class="ig-reg-grid">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" placeholder="选填" clearable />
            </el-form-item>
            <el-form-item label="所在城市">
              <el-input v-model="form.city" placeholder="选填" clearable />
            </el-form-item>
          </div>

          <el-form-item v-if="wantsDeveloper" label="技能标签">
            <el-select
              v-model="form.skillsInput"
              multiple
              filterable
              allow-create
              default-first-option
              :reserve-keyword="false"
              placeholder="输入技能后回车，如 Vue、Spring Boot、小程序（选填）"
              style="width: 100%"
            />
          </el-form-item>

          <el-button type="primary" size="large" class="ig-auth__submit" :loading="loading" @click="submit">
            注册并登录
          </el-button>
        </el-form>

        <p class="ig-auth__foot">注册即表示理解本项目为毕业设计演示环境，不产生真实资金流转</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.ig-auth {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.1fr 1fr;
  background: var(--ig-paper);
}
.ig-auth__brand {
  position: relative;
  overflow: hidden;
  padding: var(--ig-sp-8);
  display: flex;
  align-items: center;
  background: linear-gradient(150deg, var(--ig-jade-800), var(--ig-jade-600) 55%, var(--ig-jade-400));
  color: #fff;
}
.ig-auth__brand-inner { position: relative; z-index: 1; max-width: 460px; margin: auto; }
.ig-auth__grid {
  position: absolute; inset: 0; opacity: 0.14;
  background-image: linear-gradient(#fff 1px, transparent 1px), linear-gradient(90deg, #fff 1px, transparent 1px);
  background-size: 34px 34px;
  mask-image: radial-gradient(60% 60% at 30% 40%, #000, transparent);
}
.ig-auth__logo { display: flex; align-items: center; gap: var(--ig-sp-2); font-size: var(--ig-fs-lg); font-weight: 800; margin-bottom: var(--ig-sp-8); }
.ig-auth__logo b { color: #d7fff2; }
.ig-logo__mark {
  display: grid; place-items: center; width: 40px; height: 40px; border-radius: 12px;
  color: var(--ig-jade-600); background: #fff; box-shadow: 0 4px 14px rgba(0, 0, 0, 0.18);
}
.ig-auth__slogan { font-size: 32px; line-height: 1.35; font-weight: 800; margin: 0 0 var(--ig-sp-4); }
.ig-auth__desc { font-size: var(--ig-fs-base); line-height: 1.7; color: rgba(255, 255, 255, 0.86); margin: 0 0 var(--ig-sp-6); }
.ig-auth__feats { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.ig-auth__feats li { display: flex; align-items: center; gap: var(--ig-sp-2); font-size: var(--ig-fs-sm); color: rgba(255, 255, 255, 0.92); }

.ig-auth__panel { display: flex; align-items: flex-start; justify-content: center; padding: var(--ig-sp-8) var(--ig-sp-5); overflow-y: auto; }
.ig-auth__card { width: 100%; max-width: 384px; margin: auto; }
.ig-auth__card--wide { max-width: 460px; }
.ig-auth__title { font-size: var(--ig-fs-2xl); font-weight: 800; color: var(--ig-ink-900); margin: 0 0 6px; }
.ig-auth__sub { color: var(--ig-ink-500); font-size: var(--ig-fs-sm); margin: 0 0 var(--ig-sp-5); }
.ig-auth__link { color: var(--ig-jade-600); font-weight: 600; }
.ig-auth__submit { width: 100%; margin-top: var(--ig-sp-2); }
.ig-auth__foot { margin-top: var(--ig-sp-5); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); text-align: center; }

.ig-reg-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 var(--ig-sp-4); }
.ig-reg-roles { width: 100%; display: grid; grid-template-columns: 1fr 1fr; gap: var(--ig-sp-3); }
.ig-reg-role { margin-right: 0 !important; width: 100%; height: auto; padding: var(--ig-sp-3); }
.ig-reg-role :deep(.el-checkbox__label) { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; width: 100%; }
.ig-reg-role__t { display: inline-flex; align-items: center; gap: 5px; font-weight: 700; color: var(--ig-ink-800); }
.ig-reg-role small { color: var(--ig-ink-400); font-weight: 400; font-size: var(--ig-fs-xs); }

@media (max-width: 900px) {
  .ig-auth { grid-template-columns: 1fr; }
  .ig-auth__brand { display: none; }
  .ig-reg-grid { grid-template-columns: 1fr; }
}
</style>
