-- 客服功能：工单表 + 客服工作台菜单（幂等，可重复执行）
-- 执行时必须显式指定 utf8mb4：
--   docker cp customer_service.sql root:/tmp/customer_service.sql
--   docker exec root mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source /tmp/customer_service.sql"
SET NAMES utf8mb4;
USE admin_shop;

-- ============ 客服工单表 ============
CREATE TABLE IF NOT EXISTS `service_ticket` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '咨询用户',
  `username` VARCHAR(50) DEFAULT NULL COMMENT '咨询账号昵称（提交时快照）',
  `order_id` BIGINT DEFAULT NULL COMMENT '关联订单ID',
  `order_no` VARCHAR(32) DEFAULT NULL COMMENT '关联订单号',
  `content` VARCHAR(500) NOT NULL COMMENT '咨询内容',
  `reply` VARCHAR(500) DEFAULT NULL COMMENT '客服回复',
  `status` TINYINT DEFAULT 0 COMMENT '0-待回复 1-已回复',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `reply_time` DATETIME DEFAULT NULL COMMENT '回复时间',
  `reply_by` VARCHAR(50) DEFAULT NULL COMMENT '回复人',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客服咨询记录';

-- ============ 菜单：客服工作台 ============
-- root 默认全量可见；其他后台用户需 root 在「用户管理 → 授权菜单」中勾选后才会展示
REPLACE INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES (16, 0, '客服管理', '/service/manage', 'service/ServiceManageView', NULL, 2, 'Service', 5, 1);
