import { goodsRequest } from '@/utils/request'

/**
 * 一级 / 二级菜单树：GET /menu/tree（goods-admin 提供，按当前用户角色过滤）
 */
export function fetchMenuTree() {
  return goodsRequest.get('/menu/tree')
}

/**
 * 全部菜单树：GET /menu/all（仅超级管理员，用于授权配置）
 */
export function fetchAllMenuTree() {
  return goodsRequest.get('/menu/all')
}
