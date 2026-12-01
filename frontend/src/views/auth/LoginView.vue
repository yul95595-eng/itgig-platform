<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const demoAccounts = [
  { u: 'client01', label: '需求方', tone: 'client' },
  { u: 'dev01', label: '接单方', tone: 'dev' },
  { u: 'admin', label: '管理员', tone: 'admin' },
]

function useDemo(u: string) {
  form.username = u
  form.password = '123456'
}

async function submit() {
  const ok = await formRef.value?.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  try {
    await auth.login({ username: form.username.trim(), password: form.password })
    ElMessage.success(`欢迎回来，${auth.user?.nickname || form.username}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="ig-auth">
    <!-- 左侧品牌区 -->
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
        <h1 class="ig-auth__slogan">让每一份 IT 技能<br />都被看见、被结算</h1>
        <p class="ig-auth__desc">
          连接企业需求与开发者产能的一站式众包交易平台：需求发布、智能投标、资金托管、验收结算、双向评价全流程闭环。
        </p>
        <ul class="ig-auth__feats">
          <li><el-icon><Lock /></el-icon> 资金托管，验收后结算，双方安心</li>
          <li><el-icon><Medal /></el-icon> 成长等级与多维评价，优质开发者脱颖而出</li>
          <li><el-icon><ChatDotRound /></el-icon> 项目内即时沟通，进度与交付透明</li>
        </ul>
      </div>
      <div class="ig-auth__grid" aria-hidden="true" />
    </aside>

    <!-- 右侧表单区 -->
    <section class="ig-auth__panel">
      <div class="ig-auth__card">
        <div class="ig-auth__mob-logo">
          <span class="ig-logo__mark">
            <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">
              <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Z" fill="currentColor" />
            </svg>
          </span>
          <span>ITGig <b>智接</b></span>
        </div>

        <h2 class="ig-auth__title">登录你的账号</h2>
        <p class="ig-auth__sub">
          还没有账号？<RouterLink to="/register" class="ig-auth__link">立即注册</RouterLink>
        </p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" size="large" placeholder="请输入用户名" clearable>
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              placeholder="请输入密码"
              show-password
              @keyup.enter="submit"
            >
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-button type="primary" size="large" class="ig-auth__submit" :loading="loading" @click="submit">
            登 录
          </el-button>
        </el-form>

        <div class="ig-auth__demo">
          <p class="ig-auth__demo-title">演示账号（密码均 <code>123456</code>）</p>
          <div class="ig-auth__demo-chips">
            <button
              v-for="d in demoAccounts"
              :key="d.u"
              type="button"
              class="ig-demo-chip"
              :class="`is-${d.tone}`"
              @click="useDemo(d.u)"
            >
              <span class="ig-demo-chip__role">{{ d.label }}</span>
              <span class="ig-demo-chip__name">{{ d.u }}</span>
            </button>
          </div>
        </div>

        <p class="ig-auth__foot">毕业设计演示项目 · 充值与结算均为沙箱模拟，不产生真实资金流转</p>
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

/* 品牌区 */
.ig-auth__brand {
  position: relative;
  overflow: hidden;
  padding: var(--ig-sp-8);
  display: flex;
  align-items: center;
  background: linear-gradient(150deg, var(--ig-jade-700), var(--ig-jade-500) 55%, var(--ig-jade-400));
  color: #fff;
}
.ig-auth__brand-inner { position: relative; z-index: 1; max-width: 460px; margin: auto; }
.ig-auth__grid {
  position: absolute;
  inset: 0;
  opacity: 0.14;
  background-image:
    linear-gradient(#fff 1px, transparent 1px),
    linear-gradient(90deg, #fff 1px, transparent 1px);
  background-size: 34px 34px;
  mask-image: radial-gradient(60% 60% at 30% 40%, #000, transparent);
}
.ig-auth__logo {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-2);
  font-size: var(--ig-fs-lg);
  font-weight: 800;
  margin-bottom: var(--ig-sp-8);
}
.ig-auth__logo b { color: #d7fff2; }
.ig-logo__mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  color: var(--ig-jade-600);
  background: #fff;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.18);
}
.ig-auth__slogan { font-size: 34px; line-height: 1.3; font-weight: 800; margin: 0 0 var(--ig-sp-4); }
.ig-auth__desc { font-size: var(--ig-fs-base); line-height: 1.7; color: rgba(255, 255, 255, 0.86); margin: 0 0 var(--ig-sp-6); }
.ig-auth__feats { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: var(--ig-sp-3); }
.ig-auth__feats li { display: flex; align-items: center; gap: var(--ig-sp-2); font-size: var(--ig-fs-sm); color: rgba(255, 255, 255, 0.92); }
.ig-auth__feats .el-icon { font-size: 16px; }

/* 表单区 */
.ig-auth__panel { display: flex; align-items: center; justify-content: center; padding: var(--ig-sp-8) var(--ig-sp-5); }
.ig-auth__card { width: 100%; max-width: 384px; }
.ig-auth__mob-logo { display: none; align-items: center; gap: var(--ig-sp-2); font-weight: 800; font-size: var(--ig-fs-lg); margin-bottom: var(--ig-sp-5); color: var(--ig-ink-900); }
.ig-auth__mob-logo b { color: var(--ig-jade-600); }
.ig-auth__mob-logo .ig-logo__mark { color: #fff; background: linear-gradient(135deg, var(--ig-jade-600), var(--ig-jade-400)); }
.ig-auth__title { font-size: var(--ig-fs-2xl); font-weight: 800; color: var(--ig-ink-900); margin: 0 0 6px; }
.ig-auth__sub { color: var(--ig-ink-500); font-size: var(--ig-fs-sm); margin: 0 0 var(--ig-sp-6); }
.ig-auth__link { color: var(--ig-jade-600); font-weight: 600; }
.ig-auth__submit { width: 100%; margin-top: var(--ig-sp-2); }

.ig-auth__demo { margin-top: var(--ig-sp-6); padding-top: var(--ig-sp-5); border-top: 1px dashed var(--ig-ink-100); }
.ig-auth__demo-title { font-size: var(--ig-fs-xs); color: var(--ig-ink-400); margin: 0 0 var(--ig-sp-3); }
.ig-auth__demo code { background: var(--ig-ink-50); padding: 1px 6px; border-radius: 4px; }
.ig-auth__demo-chips { display: flex; gap: var(--ig-sp-2); flex-wrap: wrap; }
.ig-demo-chip {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 7px 12px;
  border-radius: var(--ig-radius);
  border: 1px solid var(--ig-ink-100);
  background: var(--ig-card);
  cursor: pointer;
  transition: all var(--ig-dur-fast) var(--ig-ease);
}
.ig-demo-chip:hover { border-color: var(--ig-jade-300); background: var(--ig-jade-50); }
.ig-demo-chip__role { font-size: 11px; color: var(--ig-ink-400); }
.ig-demo-chip__name { font-size: var(--ig-fs-sm); font-weight: 700; color: var(--ig-ink-700); }
.is-admin .ig-demo-chip__role, .is-client .ig-demo-chip__role, .is-dev .ig-demo-chip__role { color: var(--ig-jade-600); }

.ig-auth__foot { margin-top: var(--ig-sp-6); font-size: var(--ig-fs-xs); color: var(--ig-ink-400); text-align: center; }

@media (max-width: 900px) {
  .ig-auth { grid-template-columns: 1fr; }
  .ig-auth__brand { display: none; }
  .ig-auth__mob-logo { display: flex; }
}
</style>
