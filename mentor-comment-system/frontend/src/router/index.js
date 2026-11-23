import { createRouter, createWebHashHistory } from 'vue-router'
import { useAuthStore } from '../store/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/Login.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'workbench',
        name: 'workbench',
        component: () => import('../views/admin/Workbench.vue'),
        meta: { roles: ['ADMIN'], title: '工作台' }
      },
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('../views/Dashboard.vue'),
        meta: { roles: ['ADMIN'], title: '统计报表' }
      },
      {
        path: 'coverage',
        name: 'coverage',
        component: () => import('../views/admin/Coverage.vue'),
        meta: { roles: ['ADMIN'], title: '点评覆盖率' }
      },
      {
        path: 'review',
        name: 'review',
        component: () => import('../views/admin/Review.vue'),
        meta: { roles: ['ADMIN'], title: '审核与发布' }
      },
      {
        path: 'precheck',
        name: 'precheck',
        component: () => import('../views/admin/Precheck.vue'),
        meta: { roles: ['ADMIN'], title: '智能预审' }
      },
      {
        path: 'reports',
        name: 'reports',
        component: () => import('../views/admin/Reports.vue'),
        meta: { roles: ['ADMIN'], title: '报表中心' }
      },
      {
        path: 'sentiment',
        name: 'sentiment',
        component: () => import('../views/admin/Sentiment.vue'),
        meta: { roles: ['ADMIN'], title: '情感分析' }
      },
      {
        path: 'insight',
        name: 'insight',
        component: () => import('../views/admin/Insight.vue'),
        meta: { roles: ['ADMIN'], title: '趋势与词云' }
      },
      {
        path: 'people',
        name: 'people',
        component: () => import('../views/admin/People.vue'),
        meta: { roles: ['ADMIN'], title: '师生管理' }
      },
      {
        path: 'ai-config',
        name: 'ai-config',
        component: () => import('../views/admin/AiConfig.vue'),
        meta: { roles: ['ADMIN'], title: 'AI 配置' }
      },
      {
        path: 'oper-log',
        name: 'oper-log',
        component: () => import('../views/admin/OperLog.vue'),
        meta: { roles: ['ADMIN'], title: '操作日志' }
      },
      /*
       * 旧入口保留重定向。
       * 侧边栏已经不再显示它们，但书签、演示脚本、答辩 PPT 里的链接可能还是旧的，
       * 直接删掉会得到"页面不存在"——那是最没必要的故障。
       */
      { path: 'audit', redirect: { path: '/review', query: { tab: 'pending' } } },
      { path: 'unpublished', redirect: { path: '/review', query: { tab: 'unpublished' } } },
      // 系统设置页已拆成「AI 配置 / 操作日志」两个独立入口，旧地址保留重定向
      { path: 'settings', redirect: '/ai-config' },
      {
        path: 'teacher-workbench',
        name: 'teacher-workbench',
        component: () => import('../views/teacher/Workbench.vue'),
        meta: { roles: ['TEACHER'], title: '工作台' }
      },
      {
        path: 'my-students',
        name: 'my-students',
        component: () => import('../views/teacher/MyStudents.vue'),
        meta: { roles: ['TEACHER'], title: '我的学生' }
      },
      {
        path: 'feedback',
        name: 'feedback',
        component: () => import('../views/teacher/Feedback.vue'),
        meta: { roles: ['TEACHER'], title: '反馈中心' }
      },
      {
        path: 'ai-writer',
        name: 'ai-writer',
        component: () => import('../views/teacher/AiWriter.vue'),
        meta: { roles: ['TEACHER'], title: 'AI 写作助手' }
      },
      {
        path: 'my-stats',
        name: 'my-stats',
        component: () => import('../views/teacher/MyStats.vue'),
        meta: { roles: ['TEACHER'], title: '我的画像' }
      },
      {
        path: 'comments',
        name: 'comments',
        component: () => import('../views/teacher/CommentList.vue'),
        meta: { roles: ['TEACHER'], title: '我的点评' }
      },
      {
        path: 'my-comments',
        name: 'my-comments',
        component: () => import('../views/student/StudentComments.vue'),
        meta: { roles: ['STUDENT'], title: '我的点评' }
      },
      {
        path: 'todo-feedback',
        name: 'todo-feedback',
        component: () => import('../views/student/TodoFeedback.vue'),
        meta: { roles: ['STUDENT'], title: '待反馈' }
      },
      {
        path: 'my-feedback',
        name: 'my-feedback',
        component: () => import('../views/student/MyFeedback.vue'),
        meta: { roles: ['STUDENT'], title: '我的反馈' }
      },
      {
        path: 'my-teacher',
        name: 'my-teacher',
        component: () => import('../views/student/MyTeacher.vue'),
        meta: { roles: ['STUDENT'], title: '我的导师' }
      },
      {
        path: 'growth',
        name: 'growth',
        component: () => import('../views/student/Growth.vue'),
        meta: { roles: ['STUDENT'], title: '成长画像' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  if (to.meta.public) {
    // 已登录还去登录页 → 直接回首页
    if (auth.token) {
      try {
        await auth.ensureLoaded()
        return auth.homePath
      } catch (e) {
        return true
      }
    }
    return true
  }

  if (!auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  try {
    await auth.ensureLoaded()
  } catch (e) {
    return { path: '/login' }
  }

  const roles = to.meta.roles
  if (roles && roles.length && !roles.includes(auth.user?.role)) {
    return auth.homePath
  }
  return true
})

export default router
