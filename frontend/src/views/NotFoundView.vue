<script setup lang="ts">
import { useRouter } from 'vue-router'
const router = useRouter()
</script>

<template>
  <div class="nf">
    <div class="nf__body">
      <p class="nf__code">404</p>
      <h2 class="nf__title">页面走丢了</h2>
      <p class="nf__hint">你访问的地址不存在或已被移除，可返回平台首页继续浏览。</p>
      <div class="nf__actions">
        <el-button type="primary" @click="router.push('/')">回到首页</el-button>
        <el-button plain @click="router.back()">返回上一页</el-button>
      </div>
      <svg class="nf__deco" viewBox="0 0 24 24" width="120" height="120" aria-hidden="true">
        <path d="M12 2 3 7v10l9 5 9-5V7l-9-5Zm0 2.3 6.6 3.7-6.6 3.7-6.6-3.7L12 4.3ZM5 9.2l6 3.4v6.6l-6-3.3V9.2Zm14 0v6.7l-6 3.3v-6.6l6-3.4Z" fill="currentColor" />
      </svg>
    </div>
  </div>
</template>

<style scoped>
.nf {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background:
    radial-gradient(900px 400px at 15% 0%, var(--ig-jade-50), transparent),
    var(--ig-paper);
}
.nf__body {
  position: relative;
  text-align: center;
  padding: var(--ig-sp-8) var(--ig-sp-6);
  background: var(--ig-card);
  border: 1px solid var(--ig-ink-100);
  border-radius: var(--ig-radius-xl);
  box-shadow: var(--ig-shadow-md);
  max-width: 460px;
}
.nf__deco {
  position: absolute;
  right: -34px;
  top: -34px;
  color: var(--ig-jade-100);
  transform: rotate(12deg);
}
.nf__code {
  margin: 0;
  font-size: 64px;
  font-weight: 900;
  line-height: 1;
  background: linear-gradient(135deg, var(--ig-jade-600), var(--ig-jade-300));
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.nf__title { margin: var(--ig-sp-3) 0 var(--ig-sp-2); font-size: var(--ig-fs-xl); color: var(--ig-ink-900); }
.nf__hint { margin: 0 0 var(--ig-sp-5); color: var(--ig-ink-500); font-size: var(--ig-fs-sm); }
.nf__actions { display: flex; justify-content: center; gap: var(--ig-sp-3); }
</style>
