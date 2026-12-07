-- 商品、订单、菜单初始化脚本（幂等，可重复执行）
USE admin_shop;

-- 商品图片列（JSON 数组，存 /uploads/... 相对地址；兼容旧库，幂等）
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `goods` ADD COLUMN `images` VARCHAR(2000) DEFAULT NULL COMMENT ''商品图片（JSON数组）'' AFTER `stock`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'goods' AND COLUMN_NAME = 'images');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 商品描述列（纯文本，兼容旧库，幂等）
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `goods` ADD COLUMN `description` VARCHAR(1000) DEFAULT NULL COMMENT ''商品描述'' AFTER `goods_name`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'goods' AND COLUMN_NAME = 'description');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 订单表（含支付宝支付信息）
CREATE TABLE IF NOT EXISTS `orders` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `order_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT DEFAULT NULL,
  `total_amount` DECIMAL(10,2) DEFAULT NULL,
  `status` TINYINT DEFAULT NULL COMMENT '1-待支付 2-已支付 3-已取消 4-已超时',
  `pay_method` VARCHAR(20) DEFAULT NULL COMMENT '支付方式：ALIPAY',
  `trade_no` VARCHAR(64) DEFAULT NULL COMMENT '支付宝交易号',
  `pay_time` DATETIME DEFAULT NULL COMMENT '支付时间',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `order_no` (`order_no`),
  KEY `idx_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 兼容旧库：补齐订单支付字段（幂等）
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `pay_method` VARCHAR(20) DEFAULT NULL COMMENT ''支付方式：ALIPAY'' AFTER `status`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'pay_method');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `trade_no` VARCHAR(64) DEFAULT NULL COMMENT ''支付宝交易号'' AFTER `pay_method`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'trade_no');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `orders` ADD COLUMN `pay_time` DATETIME DEFAULT NULL COMMENT ''支付时间'' AFTER `trade_no`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'pay_time');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 订单状态扩展：新增 4-已超时（下单 20 分钟未支付由定时任务自动更新）
ALTER TABLE `orders` MODIFY COLUMN `status` TINYINT DEFAULT NULL COMMENT '1-待支付 2-已支付 3-已取消 4-已超时';

-- 订单明细表
CREATE TABLE IF NOT EXISTS `order_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `order_id` BIGINT NOT NULL,
  `goods_id` BIGINT NOT NULL,
  `goods_name` VARCHAR(100) NOT NULL,
  `price` DECIMAL(10,2) NOT NULL,
  `quantity` INT NOT NULL,
  `subtotal` DECIMAL(10,2) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 停用没有对应页面的菜单（角色管理、菜单管理、OA 审批）
UPDATE `sys_menu` SET `status` = 0 WHERE `id` IN (3, 4, 9, 10, 11);

-- 一级菜单：首页（无子菜单）
DELETE FROM `sys_menu` WHERE `id` = 12;
INSERT INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES (12, 0, '首页', '/dashboard', 'dashboard', NULL, 2, 'HomeFilled', 1, 1);

-- 一级菜单：商品管理 / 二级菜单：商品列表 + 商品上架
UPDATE `sys_menu` SET `menu_name` = '商品管理', `icon` = 'Goods', `sort` = 2, `status` = 1 WHERE `id` = 5;
UPDATE `sys_menu` SET `menu_name` = '商品列表', `path` = '/goods/list', `component` = 'goods/GoodsListView', `icon` = 'List', `sort` = 1, `status` = 1 WHERE `id` = 6;
DELETE FROM `sys_menu` WHERE `id` = 13;
INSERT INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES (13, 5, '商品上架', '/goods/publish', 'goods/GoodsPublishView', NULL, 2, 'Plus', 2, 1);

-- 一级菜单：订单管理 / 二级菜单：订单下单 + 订单列表
UPDATE `sys_menu` SET `menu_name` = '订单管理', `icon` = 'Document', `sort` = 3, `status` = 1 WHERE `id` = 7;
UPDATE `sys_menu` SET `menu_name` = '订单列表', `path` = '/order/list', `component` = 'order/OrderListView', `icon` = 'Tickets', `sort` = 2, `status` = 1 WHERE `id` = 8;
DELETE FROM `sys_menu` WHERE `id` = 14;
INSERT INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES (14, 7, '订单下单', '/order/create', 'order/OrderCreateView', NULL, 2, 'ShoppingCart', 1, 1);

-- 一级菜单：系统管理 / 二级菜单：用户管理
UPDATE `sys_menu` SET `menu_name` = '系统管理', `icon` = 'Setting', `sort` = 4, `status` = 1 WHERE `id` = 1;
UPDATE `sys_menu` SET `menu_name` = '用户管理', `path` = '/system/user', `component` = 'system/UserManageView', `icon` = 'User', `sort` = 1, `status` = 1 WHERE `id` = 2;
