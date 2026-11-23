import request from './request'

/**
 * 当前登录人的待办计数。
 *
 * 三角色共用一个端点，未涉及的键固定为 0（前端按 badgeKey 取值，不必按角色写三套逻辑）。
 * 全部从业务表实时推导，不依赖任何"已读/未读"状态——那种状态需要建表，
 * 而 demo 模式（H2 内存库）重启即重置，建出来的通知表在答辩现场讲不出效果。
 */
export const todoCounts = () => request.get('/todo/counts')
