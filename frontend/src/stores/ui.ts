import { ref } from 'vue'
import { defineStore } from 'pinia'

/**
 * UI 状态：门户侧栏折叠（768–1199 自动折叠）、移动端抽屉（<768）。
 * 监听器在 store 创建时全局注册（store 为应用级单例，无需随组件卸载清理）。
 */
export const useUiStore = defineStore('ui', () => {
  const sidebarCollapsed = ref(window.innerWidth < 1200 && window.innerWidth >= 768)
  const mobileDrawer = ref(false)
  const isMobile = ref(window.innerWidth < 768)

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function setDrawer(open: boolean) {
    mobileDrawer.value = open
  }

  function syncBreakpoint() {
    const w = window.innerWidth
    const wasMobile = isMobile.value
    isMobile.value = w < 768
    if (!isMobile.value) mobileDrawer.value = false
    if (wasMobile !== isMobile.value) return
    // 跨越 1200 / 768 边界时自动调整折叠态
    if (w < 1200 && w >= 768) sidebarCollapsed.value = true
    if (w >= 1200) sidebarCollapsed.value = false
  }

  window.addEventListener('resize', syncBreakpoint)

  return { sidebarCollapsed, mobileDrawer, isMobile, toggleSidebar, setDrawer }
})
