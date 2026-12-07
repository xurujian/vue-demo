-- 角色与菜单授权（幂等，可重复执行）
-- 重要：显式指定客户端字符集，避免默认 latin1 导致中文双重编码
SET NAMES utf8mb4;
USE admin_shop;

-- ============ 用户表：角色字段 ============
-- ROOT-超级管理员（全部功能） ADMIN-后台用户（按授权菜单展示） USER-普通用户（只看下单相关）
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `role` VARCHAR(20) DEFAULT ''USER'' COMMENT ''ROOT-超级管理员 ADMIN-后台用户 USER-普通用户'' AFTER `phone`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'role');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- admin 为超级管理员（root）；xrj 为迁移前的存量后台账户（一次性设置，不会影响后续新建用户）
UPDATE `sys_user` SET `role` = 'ROOT' WHERE `username` = 'admin';
UPDATE `sys_user` SET `role` = 'ADMIN' WHERE `username` = 'xrj';

-- ============ 用户菜单授权表 ============
CREATE TABLE IF NOT EXISTS `sys_user_menu` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `menu_id` BIGINT NOT NULL COMMENT '菜单ID',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_menu` (`user_id`, `menu_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户菜单授权';

-- 存量后台用户默认只授予首页 + 订单模块；商品管理/系统管理默认仅 root 可见，需由 root 在授权界面勾选
INSERT IGNORE INTO `sys_user_menu` (`user_id`, `menu_id`)
SELECT u.`id`, m.`id`
FROM `sys_user` u
JOIN `sys_menu` m ON m.`id` IN (7, 8, 12, 14, 15)
WHERE u.`role` = 'ADMIN';
