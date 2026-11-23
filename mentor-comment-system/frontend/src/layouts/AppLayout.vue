<template>
  <div class="layout">
    <!-- 侧边栏：宽屏常驻，窄屏（≤900）脱离文档流由汉堡按钮唤起 -->
    <aside class="sidebar" :class="{ collapsed: menuCollapsed, open: drawerOpen }">
      <div class="side-logo">
        <div class="side-logo-icon">
          <el-icon :size="20"><Reading /></el-icon>
        </div>
        <div v-show="!menuCollapsed" class="side-logo-text">
          <div class="t1">学业导师点评</div>
          <div class="t2">分析系统</div>
        </div>
      </div>

      <el-menu
        :default-active="activeMenu"
        :collapse="menuCollapsed"
        :collapse-transition="false"
        class="side-menu"
        router
      >
        <template v-for="m in menus" :key="m.path">
          <el-menu-item :index="m.path">
            <el-icon><component :is="m.icon" /></el-icon>
            <template #title>
              <span class="menu-title">{{ m.label }}</span>
              <span v-if="m.badge" class="menu-badge">{{ m.badge }}</span>
            </template>
          </el-menu-item>
        </template>
      </el-menu>

      <div class="side-foot">
        <button class="collapse-btn" type="button" @click="manualCollapsed = !manualCollapsed">
          <el-icon><component :is="menuCollapsed ? 'Expand' : 'Fold'" /></el-icon>
        </button>
      </div>
    </aside>

    <!-- 抽屉态遮罩：点空白处收起侧栏，符合移动端/窄屏的操作直觉 -->
    <div v-if="isNarrow && drawerOpen" class="side-mask" @click="drawerOpen = false" />

    <!-- 主区域 -->
    <div class="main">
      <header class="topbar">
        <div class="topbar-left">
          <!-- 窄屏才出现的汉堡按钮：侧栏已经移出文档流，没有它就没入口 -->
          <button
            v-if="isNarrow"
            class="hamburger"
            type="button"
            aria-label="展开菜单"
            @click="drawerOpen = true"
          >
            <el-icon><Operation /></el-icon>
          </button>
          <el-icon class="crumb-icon"><component :is="currentIcon" /></el-icon>
          <!--
            面包屑而不是标题：页面内已经有 20px 的页标题 + 副标题，
            顶栏再放一个 16px 的同名标题就是同一句话说两遍。
            这里只承担「我在哪、怎么回去」的定位功能，视觉权重降到 13px。
          -->
          <nav class="crumb" aria-label="位置">
            <button type="button" class="crumb-root" @click="goHome">工作台</button>
            <span class="crumb-sep">/</span>
            <span class="crumb-cur">{{ currentTitle }}</span>
          </nav>
        </div>
        <div class="topbar-right">
          <ThemeSwitch />

          <el-tag
            v-if="auth.isAdmin"
            type="info"
            effect="plain"
            round
            size="small"
            class="role-tag"
          >
            {{ auth.roleLabel }}
          </el-tag>
          <el-tag v-else type="success" effect="plain" round size="small" class="role-tag">
            {{ auth.roleLabel }}
          </el-tag>

          <el-dropdown trigger="click" @command="onCommand">
            <div class="user">
              <div class="avatar">{{ avatarText }}</div>
              <div class="user-meta">
                <div class="uname">{{ auth.user?.realName || auth.user?.username }}</div>
                <div class="urole">{{ auth.user?.bizNo || auth.user?.username }}</div>
              </div>
              <el-icon class="caret"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>
                  {{ auth.user?.username }} · {{ auth.roleLabel }}
                </el-dropdown-item>
                <el-dropdown-item divided command="password">
                  <el-icon><Lock /></el-icon> 修改密码
                </el-dropdown-item>
                <el-dropdown-item command="logout">
                  <el-icon><SwitchButton /></el-icon> 退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="content">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>

    <!-- 全局 AI 小助手：三角色可见，Key 复用教务端配置 -->
    <AiAssistant />

    <!-- 修改密码：三角色通用，入口在右上角用户菜单 -->
    <ChangePasswordDialog v-model="showPassword" @changed="onPasswordChanged" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '../store/auth'
import AiAssistant from '../components/AiAssistant.vue'
import ChangePasswordDialog from '../components/ChangePasswordDialog.vue'
import ThemeSwitch from '../components/ThemeSwitch.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const showPassword = ref(false)

/**
 * 响应式骨架。
 *
 * 1180 以下：侧栏强制折叠成图标，让出 164px 给内容（1024 投影档就是靠这一档救回来的）。
 * 900 以下：侧栏脱离文档流改抽屉式，由顶栏汉堡按钮唤起。
 *
 * 用 matchMedia 而不是 resize 监听：只在跨过断点时触发一次，
 * 拖动窗口不会每帧重算 collapsed，避免内容跟着抖。
 */
const mqCompact = window.matchMedia('(max-width: 1180px)')
const mqNarrow = window.matchMedia('(max-width: 900px)')
const isCompact = ref(mqCompact.matches)
const isNarrow = ref(mqNarrow.matches)

/** 手动开关只在宽屏生效：窄屏下折叠是强制的，否则内容会被挤成一条 */
const manualCollapsed = ref(false)
const collapsed = computed(() => isCompact.value || manualCollapsed.value)
const drawerOpen = ref(false)

/**
 * 真正作用到侧栏的折叠态。
 * 窄屏是抽屉：抽屉里必须是完整菜单（带文字），不能被 collapsed 压成 64px 图标条，
 * 否则用户拉开抽屉只看到一列图标，等于没有菜单。
 */
const menuCollapsed = computed(() => collapsed.value && !isNarrow.value)

function onBreakpointChange() {
  isCompact.value = mqCompact.matches
  isNarrow.value = mqNarrow.matches
  if (!isNarrow.value) drawerOpen.value = false
}

/** 路由变化后自动收起抽屉：点完菜单就该看到页面，不该再手动关一次 */
watch(
  () => route.path,
  () => {
    drawerOpen.value = false
  }
)

/**
 * 侧边栏菜单（平铺）。
 *
 * 每个入口都对应一个独立页面与真实数据源，不把同一个页面换个图标重复挂：
 *  - ADMIN：工作台/报表/情感/趋势是四种不同视角（待办聚合 · 导出 · 情感分布 · 时序与词频）；
 *  - TEACHER：去掉了"预审建议"（后端 /ai/precheck 仅教务开放）与"情感洞察"（与"我的画像"数据重复）；
 *  - STUDENT："待反馈 / 我的反馈"是同一份点评的两种待办视角，定位不同（未反馈待办 vs 已反馈档案）。
 */
const ALL_MENUS = {
  ADMIN: [
    { path: '/workbench', label: '工作台', icon: 'House' },
    { path: '/dashboard', label: '统计报表', icon: 'DataAnalysis' },
    { path: '/coverage', label: '点评覆盖率', icon: 'PieChart' },
    { path: '/review', label: '审核与发布', icon: 'Stamp', badgeKey: 'pending' },
    { path: '/precheck', label: '智能预审', icon: 'MagicStick' },
    { path: '/reports', label: '报表中心', icon: 'Download' },
    { path: '/sentiment', label: '情感分析', icon: 'TrendCharts' },
    { path: '/insight', label: '趋势与词云', icon: 'DataLine' },
    { path: '/people', label: '师生管理', icon: 'UserFilled' },
    { path: '/ai-config', label: 'AI 配置', icon: 'Setting' },
    { path: '/oper-log', label: '操作日志', icon: 'Tickets' }
  ],
  TEACHER: [
    { path: '/teacher-workbench', label: '工作台', icon: 'House' },
    { path: '/comments', label: '我的点评', icon: 'Document', badgeKey: 'returned' },
    { path: '/my-students', label: '我的学生', icon: 'User' },
    { path: '/my-stats', label: '我的画像', icon: 'TrendCharts' },
    { path: '/feedback', label: '反馈中心', icon: 'ChatDotSquare', badgeKey: 'pendingFeedback' },
    { path: '/ai-writer', label: 'AI 写作助手', icon: 'MagicStick' }
  ],
  STUDENT: [
    { path: '/my-comments', label: '我的点评', icon: 'Document' },
    { path: '/todo-feedback', label: '待反馈', icon: 'EditPen', badgeKey: 'pendingFeedback' },
    { path: '/my-feedback', label: '我的反馈', icon: 'ChatDotSquare' },
    { path: '/my-teacher', label: '我的导师', icon: 'UserFilled' },
    { path: '/growth', label: '成长画像', icon: 'TrendCharts' }
  ]
}

const menus = computed(() => {
  const list = ALL_MENUS[auth.user?.role] || []
  return list.map((m) => {
    // 角标数字按 badgeKey 从统一的 todo 对象取，未配置 key 的菜单不显示角标
    const n = m.badgeKey ? Number(auth.todo?.[m.badgeKey] || 0) : 0
    return { ...m, badge: n > 0 ? (n > 99 ? '99+' : String(n)) : '' }
  })
})

const activeMenu = computed(() => route.path)
const currentTitle = computed(() => route.meta?.title || '工作台')
const currentIcon = computed(() => {
  const all = ALL_MENUS.ADMIN.concat(ALL_MENUS.TEACHER, ALL_MENUS.STUDENT)
  const hit = all.find((m) => m.path === route.path)
  return hit?.icon || 'Grid'
})
const avatarText = computed(() => {
  const n = auth.user?.realName || auth.user?.username || '?'
  return n.slice(0, 1).toUpperCase()
})

onMounted(() => {
  auth.refreshPending()
  mqCompact.addEventListener('change', onBreakpointChange)
  mqNarrow.addEventListener('change', onBreakpointChange)
})

onBeforeUnmount(() => {
  mqCompact.removeEventListener('change', onBreakpointChange)
  mqNarrow.removeEventListener('change', onBreakpointChange)
})

function goHome() {
  if (route.path !== auth.homePath) router.push(auth.homePath)
}

async function onCommand(cmd) {
  if (cmd === 'password') {
    showPassword.value = true
    return
  }
  if (cmd === 'logout') {
    try {
      await ElMessageBox.confirm('确认退出登录？', '提示', {
        type: 'warning',
        confirmButtonText: '退出',
        cancelButtonText: '取消'
      })
    } catch (e) {
      return
    }
    await auth.doLogout()
    router.replace('/login')
  }
}

/**
 * 改密成功：后端已踢掉全部会话，这里只清本地状态并回登录页。
 * 不走 auth.doLogout()，否则会再打一次 /auth/logout 拿到 401，
 * 把「密码已修改」的提示覆盖成「登录已失效」。
 */
function onPasswordChanged() {
  ElMessage.success('密码已修改，请用新密码重新登录')
  auth.clearSession()
  router.replace('/login')
}
</script>

<style scoped>
.layout {
  display: flex;
  height: 100vh;
  overflow: hidden;
}

/* 侧边栏 */
.sidebar {
  width: 228px;
  flex-shrink: 0;
  background: var(--mc-sidebar);
  display: flex;
  flex-direction: column;
  transition: width 0.18s ease;
}
.sidebar.collapsed {
  width: 64px;
}

/* 抽屉态遮罩：只在 ≤900 且抽屉打开时渲染 */
.side-mask {
  position: fixed;
  inset: 0;
  z-index: 1001;
  background: rgba(15, 23, 42, 0.42);
}

/* 汉堡按钮：窄屏唯一侧栏入口 */
.hamburger {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--mc-border);
  background: var(--mc-card);
  color: var(--mc-text-2);
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
  font-size: var(--icon-sm);
}
.hamburger:hover {
  color: var(--mc-primary);
  border-color: var(--mc-primary);
}
.side-logo {
  height: 64px;
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 0 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
}
.side-logo-icon {
  width: 34px;
  height: 34px;
  border-radius: var(--mc-radius-sm);
  background: linear-gradient(135deg, var(--mc-primary-2), var(--mc-primary));
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--mc-on-primary);
  flex-shrink: 0;
}
.side-logo-text .t1 {
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 0.3px;
  line-height: 1.2;
}
.side-logo-text .t2 {
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
  line-height: 1.4;
}
.side-menu {
  flex: 1;
  border-right: none;
  background: transparent;
  padding: 12px 10px;
  overflow-y: auto;
}
.side-menu :deep(.el-menu-item) {
  color: rgba(255, 255, 255, 0.72);
  height: 44px;
  border-radius: var(--mc-radius-sm);
  margin-bottom: 4px;
  font-size: 13px;
}
.side-menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.07);
  color: #fff;
}
.side-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(135deg, var(--mc-primary), var(--mc-primary-2));
  color: var(--mc-on-primary);
  font-weight: 600;
  box-shadow: 0 4px 12px rgba(43, 92, 230, 0.35);
}
.side-menu :deep(.el-menu-item .el-icon) {
  font-size: var(--icon-sm);
}
.menu-title {
  margin-left: 2px;
}
.menu-badge {
  margin-left: auto;
  background: #f04438;
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: var(--mc-radius-sm);
  text-align: center;
  font-weight: 600;
}
.side-foot {
  padding: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
}
.collapse-btn {
  width: 100%;
  height: 36px;
  border: none;
  background: rgba(255, 255, 255, 0.06);
  color: rgba(255, 255, 255, 0.7);
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}
.collapse-btn:hover {
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
}

/* 主区域 */
.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.topbar {
  height: 64px;
  flex-shrink: 0;
  background: var(--mc-card);
  border-bottom: 1px solid var(--mc-border-weak);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}
.topbar-left {
  display: flex;
  align-items: center;
  gap: 9px;
}
.crumb-icon {
  color: var(--mc-primary);
  font-size: 16px;
}
.crumb {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
}
.crumb-root {
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  color: var(--mc-text-3);
  cursor: pointer;
  border-radius: var(--mc-radius-sm);
}
.crumb-root:hover {
  color: var(--mc-primary);
}
.crumb-sep {
  color: var(--mc-text-4);
  font-size: 12px;
}
.crumb-cur {
  color: var(--mc-text-1);
  font-weight: 600;
}
.topbar-right {
  display: flex;
  align-items: center;
  gap: 16px;
}
.role-tag {
  font-weight: 500;
}
.user {
  display: flex;
  align-items: center;
  gap: 9px;
  cursor: pointer;
  padding: 5px 8px;
  border-radius: var(--mc-radius-sm);
  transition: background 0.15s;
}
.user:hover {
  background: var(--mc-hover);
}
.avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--mc-primary), var(--mc-primary-2));
  color: var(--mc-on-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 14px;
}
.user-meta {
  line-height: 1.3;
}
.uname {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.urole {
  font-size: 12px;
  color: var(--mc-text-3);
}
.caret {
  color: var(--mc-text-3);
  font-size: 12px;
}
.content {
  flex: 1;
  overflow-y: auto;
  min-height: 0;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.16s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

/* ---------------------------------------------------------------------------
   响应式骨架
   页面层各自做了 15 处断点，但最外层骨架不响应时，页面再怎么调也只能在
   剩下的宽度里将就。这两档断点补的就是骨架本身。
   --------------------------------------------------------------------------- */

/* 1180 以下：侧栏收到图标态（64px），内容多出 164px。
   1024 投影档靠这一档救回来——审核队列表格最小 820px，748px 装不下，
   收到 64px 后可用 912px，刚好放得下。 */
@media (max-width: 1180px) {
  .sidebar {
    width: 64px;
  }
  .side-logo {
    padding: 0 15px;
  }
  .side-menu {
    padding: 12px 8px;
  }
  .side-foot {
    display: none;
  }
}

/* 900 以下：侧栏脱离文档流改抽屉，内容拿满宽。
   抽屉里恢复完整菜单（menuCollapsed 已排除窄屏），否则拉开只看到一列图标。 */
@media (max-width: 900px) {
  .sidebar {
    position: fixed;
    top: 0;
    bottom: 0;
    left: 0;
    z-index: 1002;
    width: 228px;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
    box-shadow: 4px 0 24px rgba(15, 23, 42, 0.18);
  }
  .sidebar.open {
    transform: none;
  }
  .sidebar.open .side-logo-text {
    display: block;
  }
  .topbar {
    padding: 0 16px;
  }
  .user-meta {
    display: none;
  }
  .content {
    /* 抽屉遮罩盖住内容时仍可滚动，避免"看起来卡住" */
    -webkit-overflow-scrolling: touch;
  }
}
</style>
