import { goodsRequest } from '@/utils/request'

/**
 * 当前登录用户信息：GET /user/current（goods-admin）
 * 返回 { userId, username, nickname, role }
 */
export function fetchCurrentUser() {
  return goodsRequest.get('/user/current')
}

/**
 * 修改当前登录用户密码：POST /user/changePassword（goods-admin）
 * 请求体 { oldPassword, newPassword }
 */
export function changePassword(data) {
  return goodsRequest.post('/user/changePassword', data)
}

/**
 * 创建账户：POST /user/create（goods-admin）
 * 请求体 { username, password, nickname, phone, role }
 */
export function createUser(data) {
  return goodsRequest.post('/user/create', data)
}

/**
 * 用户列表：GET /user/list（仅超级管理员）
 */
export function fetchUserList() {
  return goodsRequest.get('/user/list')
}

/**
 * 指定用户已授权菜单与角色：GET /user/granted?userId=（仅超级管理员）
 * 返回 { role, menuIds }
 */
export function fetchGrantedMenus(userId) {
  return goodsRequest.get('/user/granted', { params: { userId } })
}

/**
 * 设置用户角色并授予后台菜单：POST /user/grant（仅超级管理员）
 * 请求体 { userId, role, menuIds }
 */
export function grantMenus(data) {
  return goodsRequest.post('/user/grant', data)
}
