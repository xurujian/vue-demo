-- 商品后台 + 交易系统拆分：收货地址、退款退货、订单地址快照（幂等，可重复执行）
-- 重要：显式指定客户端字符集，避免默认 latin1 导致中文菜单/注释双重编码
SET NAMES utf8mb4;
USE admin_shop;

-- ============ 订单表：收货地址快照字段 ============
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `address_id` BIGINT DEFAULT NULL COMMENT ''收货地址ID'' AFTER `pay_time`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'address_id');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `receiver_name` VARCHAR(50) DEFAULT NULL COMMENT ''收货人姓名（下单快照）'' AFTER `address_id`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'receiver_name');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `receiver_phone` VARCHAR(20) DEFAULT NULL COMMENT ''收货人电话（下单快照）'' AFTER `receiver_name`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'receiver_phone');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `receiver_address` VARCHAR(255) DEFAULT NULL COMMENT ''收货地址（下单快照）'' AFTER `receiver_phone`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'receiver_address');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 订单状态扩展：5-已退款 6-已退货
ALTER TABLE `orders` MODIFY COLUMN `status` TINYINT DEFAULT NULL
  COMMENT '1-待支付 2-已支付 3-已取消 4-已超时 5-已退款 6-已退货';

-- ============ 收货地址表 ============
CREATE TABLE IF NOT EXISTS `user_address` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '所属用户',
  `receiver_name` VARCHAR(50) NOT NULL COMMENT '收货人姓名',
  `receiver_phone` VARCHAR(20) NOT NULL COMMENT '收货人手机号',
  `receiver_address` VARCHAR(255) NOT NULL COMMENT '收货详细地址',
  `is_default` TINYINT DEFAULT 0 COMMENT '1-默认地址 0-普通地址',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收货地址';

-- ============ 退款 / 退货记录表 ============
CREATE TABLE IF NOT EXISTS `order_refund` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT NOT NULL COMMENT '订单ID',
  `order_no` VARCHAR(32) DEFAULT NULL COMMENT '订单号',
  `user_id` BIGINT DEFAULT NULL COMMENT '申请用户',
  `type` VARCHAR(20) NOT NULL COMMENT 'REFUND-仅退款 RETURN-退货退款',
  `amount` DECIMAL(10,2) DEFAULT NULL COMMENT '退款金额',
  `reason` VARCHAR(500) DEFAULT NULL COMMENT '申请原因',
  `status` TINYINT DEFAULT 1 COMMENT '1-处理中 2-退款成功',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `finish_time` DATETIME DEFAULT NULL COMMENT '完成时间',
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='退款退货记录';

-- ============ 菜单：订单管理下新增「收货地址」 ============
DELETE FROM `sys_menu` WHERE `id` = 15;
INSERT INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES (15, 7, '收货地址', '/order/address', 'order/AddressView', NULL, 2, 'Location', 3, 1);
