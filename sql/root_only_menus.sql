-- 商品管理 / 系统管理默认仅 root 可见（一次性执行）
-- 撤销非 root 用户对这两类菜单的已有授权；如后续需要开放，由 root 在「系统管理 → 用户管理 → 授权菜单」中勾选保存
SET NAMES utf8mb4;
USE admin_shop;

DELETE um FROM `sys_user_menu` um
JOIN `sys_user` u ON u.`id` = um.`user_id`
JOIN `sys_menu` m ON m.`id` = um.`menu_id`
WHERE u.`role` <> 'ROOT'
  AND (m.`path` = '/goods' OR m.`path` LIKE '/goods/%'
       OR m.`path` = '/system' OR m.`path` LIKE '/system/%');
