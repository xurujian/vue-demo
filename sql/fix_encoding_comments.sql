-- 修复脚本执行时 latin1 客户端导致的双重编码（一次性，可重复执行：菜单名带特征判断）
USE admin_shop;
SET NAMES utf8mb4;

-- 菜单名：仅当检测到双重编码特征（HEX 以 C3A6 开头，即 æ）时还原
UPDATE `sys_menu`
SET `menu_name` = CONVERT(BINARY(CONVERT(`menu_name` USING latin1)) USING utf8mb4)
WHERE `id` = 15 AND HEX(`menu_name`) LIKE 'C3A6%';

-- user_address：表/字段注释
ALTER TABLE `user_address`
  MODIFY COLUMN `user_id` BIGINT NOT NULL COMMENT '所属用户',
  MODIFY COLUMN `receiver_name` VARCHAR(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '收货人姓名',
  MODIFY COLUMN `receiver_phone` VARCHAR(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT '收货人手机号',
  MODIFY COLUMN `receiver_address` VARCHAR(255) COLLATE utf8mb4_general_ci NOT NULL COMMENT '收货详细地址',
  MODIFY COLUMN `is_default` TINYINT DEFAULT 0 COMMENT '1-默认地址 0-普通地址',
  COMMENT = '收货地址';

-- order_refund：表/字段注释
ALTER TABLE `order_refund`
  MODIFY COLUMN `order_id` BIGINT NOT NULL COMMENT '订单ID',
  MODIFY COLUMN `order_no` VARCHAR(32) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '订单号',
  MODIFY COLUMN `user_id` BIGINT DEFAULT NULL COMMENT '申请用户',
  MODIFY COLUMN `type` VARCHAR(20) COLLATE utf8mb4_general_ci NOT NULL COMMENT 'REFUND-仅退款 RETURN-退货退款',
  MODIFY COLUMN `amount` DECIMAL(10,2) DEFAULT NULL COMMENT '退款金额',
  MODIFY COLUMN `reason` VARCHAR(500) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '申请原因',
  MODIFY COLUMN `status` TINYINT DEFAULT 1 COMMENT '1-处理中 2-退款成功',
  MODIFY COLUMN `finish_time` DATETIME DEFAULT NULL COMMENT '完成时间',
  COMMENT = '退款退货记录';

-- orders：仅修复注释，列定义保持不变
ALTER TABLE `orders`
  MODIFY COLUMN `status` TINYINT DEFAULT NULL COMMENT '1-待支付 2-已支付 3-已取消 4-已超时 5-已退款 6-已退货',
  MODIFY COLUMN `pay_method` VARCHAR(20) DEFAULT NULL COMMENT '支付方式：ALIPAY',
  MODIFY COLUMN `trade_no` VARCHAR(64) DEFAULT NULL COMMENT '支付宝交易号',
  MODIFY COLUMN `pay_time` DATETIME DEFAULT NULL COMMENT '支付时间',
  MODIFY COLUMN `address_id` BIGINT DEFAULT NULL COMMENT '收货地址ID',
  MODIFY COLUMN `receiver_name` VARCHAR(50) DEFAULT NULL COMMENT '收货人姓名（下单快照）',
  MODIFY COLUMN `receiver_phone` VARCHAR(20) DEFAULT NULL COMMENT '收货人电话（下单快照）',
  MODIFY COLUMN `receiver_address` VARCHAR(255) DEFAULT NULL COMMENT '收货地址（下单快照）';

-- goods.images：注释双重编码修复
ALTER TABLE `goods`
  MODIFY COLUMN `images` VARCHAR(2000) DEFAULT NULL COMMENT '商品图片（JSON数组）';

-- sys_user.role：角色注释双重编码修复
ALTER TABLE `sys_user`
  MODIFY COLUMN `role` VARCHAR(20) DEFAULT 'USER' COMMENT 'ROOT-超级管理员 ADMIN-后台用户 USER-普通用户';

-- sys_user_menu：表/字段注释双重编码修复
ALTER TABLE `sys_user_menu`
  MODIFY COLUMN `user_id` BIGINT NOT NULL COMMENT '用户ID',
  MODIFY COLUMN `menu_id` BIGINT NOT NULL COMMENT '菜单ID',
  COMMENT = '用户菜单授权';
