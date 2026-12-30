-- ============================================================
-- admin_shop 数据库初始化脚本（干净版）
-- 内容：表结构 + root(admin) 账号 + 菜单数据
-- 不包含：商品、订单、收货地址、其他用户账号等任何业务/个人数据
--
-- 执行方式（必须显式指定 utf8mb4，否则中文会双重编码）：
--   docker cp init_clean_root.sql root:/tmp/init_clean_root.sql
--   docker exec root mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source /tmp/init_clean_root.sql"
--
-- 幂等说明：
--   表      CREATE TABLE IF NOT EXISTS（已存在则跳过，不会清空数据）
--   菜单    REPLACE INTO（以固定 ID 覆盖为当前标准菜单）
--   root    INSERT IGNORE（已存在则不覆盖，不会重置已修改的密码）
--
-- 初始账号：admin / 123456（BCrypt 密文，部署后请及时修改）
-- 如需要其他初始密码，可用项目的 PasswordEncoderTest 或任意 BCrypt 工具
-- 生成 60 位密文后替换下方 INSERT 中的 password 值。
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `admin_shop`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `admin_shop`;

-- ------------------------------------------------------------
-- 1. 商品表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `goods` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `goods_name` VARCHAR(100) NOT NULL,
  `description` VARCHAR(1000) DEFAULT NULL COMMENT '商品描述',
  `price` DECIMAL(10,2) DEFAULT NULL,
  `stock` INT DEFAULT 0,
  `images` VARCHAR(2000) DEFAULT NULL COMMENT '商品图片（JSON数组）',
  `status` TINYINT DEFAULT 1,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ------------------------------------------------------------
-- 2. 订单表（含支付信息与收货地址快照）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `orders` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `order_no` VARCHAR(32) NOT NULL,
  `user_id` BIGINT DEFAULT NULL,
  `total_amount` DECIMAL(10,2) DEFAULT NULL,
  `status` TINYINT DEFAULT NULL COMMENT '1-待支付 2-已支付 3-已取消 4-已超时 5-已退款 6-已退货',
  `pay_method` VARCHAR(20) DEFAULT NULL COMMENT '支付方式：ALIPAY',
  `trade_no` VARCHAR(64) DEFAULT NULL COMMENT '支付宝交易号',
  `pay_time` DATETIME DEFAULT NULL COMMENT '支付时间',
  `address_id` BIGINT DEFAULT NULL COMMENT '收货地址ID',
  `receiver_name` VARCHAR(50) DEFAULT NULL COMMENT '收货人姓名（下单快照）',
  `receiver_phone` VARCHAR(20) DEFAULT NULL COMMENT '收货人电话（下单快照）',
  `receiver_address` VARCHAR(255) DEFAULT NULL COMMENT '收货地址（下单快照）',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `order_no` (`order_no`),
  KEY `idx_trade_no` (`trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ------------------------------------------------------------
-- 3. 订单明细表
-- ------------------------------------------------------------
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

-- ------------------------------------------------------------
-- 4. 退款退货记录表
-- ------------------------------------------------------------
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

-- ------------------------------------------------------------
-- 5. 收货地址表
-- ------------------------------------------------------------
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

-- ------------------------------------------------------------
-- 6. 用户表（role：ROOT 超级管理员 / ADMIN 后台用户 / USER 普通用户）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(50) NOT NULL COMMENT '账号',
  `password` VARCHAR(100) NOT NULL COMMENT '密码（BCrypt加密）',
  `nickname` VARCHAR(50) DEFAULT NULL,
  `phone` VARCHAR(20) DEFAULT NULL,
  `email` VARCHAR(100) DEFAULT NULL,
  `role` VARCHAR(20) DEFAULT 'USER' COMMENT 'ROOT-超级管理员 ADMIN-后台用户 USER-普通用户',
  `status` TINYINT DEFAULT 1 COMMENT '1启用 0禁用',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `username` (`username`),
  UNIQUE KEY `uk_sys_user_phone` (`phone`),
  UNIQUE KEY `uk_sys_user_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ------------------------------------------------------------
-- 7. 菜单表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_menu` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `parent_id` BIGINT DEFAULT 0 COMMENT '父菜单id',
  `menu_name` VARCHAR(50) NOT NULL,
  `path` VARCHAR(100) DEFAULT NULL COMMENT '路由地址',
  `component` VARCHAR(100) DEFAULT NULL COMMENT '前端组件',
  `perms` VARCHAR(100) DEFAULT NULL COMMENT '权限标识 sys:user:list',
  `type` TINYINT DEFAULT NULL COMMENT '1目录 2菜单 3按钮',
  `icon` VARCHAR(100) DEFAULT NULL,
  `sort` INT DEFAULT 0,
  `status` TINYINT DEFAULT 1,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ------------------------------------------------------------
-- 8. 用户菜单授权表（root 授权后台用户可见菜单）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user_menu` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `menu_id` BIGINT NOT NULL COMMENT '菜单ID',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_menu` (`user_id`,`menu_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户菜单授权';

-- ------------------------------------------------------------
-- 9. 客服会话：service_ticket 会话头 + service_message 多轮消息
--    （AI 自动回复：大模型优先，未配置 Key 时走本地 FAQ，未命中转人工）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `service_ticket` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '咨询用户',
  `username` VARCHAR(50) DEFAULT NULL COMMENT '咨询账号昵称（提交时快照）',
  `order_id` BIGINT DEFAULT NULL COMMENT '关联订单ID',
  `order_no` VARCHAR(32) DEFAULT NULL COMMENT '关联订单号',
  `content` VARCHAR(500) NOT NULL COMMENT '兼容旧版：首条咨询内容',
  `reply` VARCHAR(500) DEFAULT NULL COMMENT '兼容旧版：客服回复',
  `status` TINYINT DEFAULT 0 COMMENT '兼容旧版：0-待回复 1-已回复',
  `need_human` TINYINT DEFAULT 0 COMMENT '1-需要人工介入 0-机器人接待',
  `last_message` VARCHAR(500) DEFAULT NULL COMMENT '最后一条消息摘要',
  `last_time` DATETIME DEFAULT NULL COMMENT '最后一条消息时间',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `reply_time` DATETIME DEFAULT NULL COMMENT '回复时间',
  `reply_by` VARCHAR(50) DEFAULT NULL COMMENT '回复人',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客服会话';

CREATE TABLE IF NOT EXISTS `service_message` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `ticket_id` BIGINT NOT NULL COMMENT '会话ID',
  `sender_type` VARCHAR(10) NOT NULL COMMENT 'USER-用户 AI-智能助手 STAFF-人工客服 SYSTEM-系统提示',
  `sender_id` BIGINT DEFAULT NULL COMMENT '发送人ID（AI/SYSTEM 为空）',
  `sender_name` VARCHAR(50) DEFAULT NULL COMMENT '发送人名称',
  `content` VARCHAR(500) NOT NULL COMMENT '消息内容',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ticket_id` (`ticket_id`),
  KEY `idx_ticket_msg` (`ticket_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='客服会话消息';

-- ------------------------------------------------------------
-- 初始账号：root（超级管理员）
-- 已存在则跳过，不会覆盖已修改的密码
-- ------------------------------------------------------------
INSERT IGNORE INTO `sys_user` (`id`, `username`, `password`, `nickname`, `phone`, `role`, `status`)
VALUES (1, 'admin', '$2a$10$DsTsOZVm3cL7.xhrZmcHRut0c3jTnS12xdlgmo2iI2gd32DA/h2UW', '超级管理员', NULL, 'ROOT', 1);

-- ------------------------------------------------------------
-- 菜单数据（仅当前启用的 11 个菜单，固定 ID 便于与代码中的常量对应）
-- 已废弃的旧菜单（角色管理/菜单管理/OA审批，ID 3/4/9/10/11）不再创建
-- 说明：root 全量可见，无需授权记录；后台用户由 root 在「用户管理 → 授权菜单」中配置
-- ------------------------------------------------------------
REPLACE INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`) VALUES
(1,  0, '系统管理', '/system',        'Layout',                    NULL,              1, 'Setting',      4, 1),
(2,  1, '用户管理', '/system/user',   'system/UserManageView',     'sys:user:list',   2, 'User',         1, 1),
(27, 1, '操作日志', '/system/operation-log', 'system/OperationLogView', 'sys:log:list', 2, 'Document', 2, 1),
(5,  0, '商品管理', '/goods',         'Layout',                    NULL,              1, 'Goods',        2, 1),
(6,  5, '商品列表', '/goods/list',    'goods/GoodsListView',       'goods:list',      2, 'List',         1, 1),
(7,  0, '订单管理', '/order',         'Layout',                    NULL,              1, 'Document',     3, 1),
(8,  7, '订单列表', '/order/list',    'order/OrderListView',       'order:list',      2, 'Tickets',      2, 1),
(12, 0, '首页',     '/dashboard',     'dashboard',                 NULL,              2, 'HomeFilled',   1, 1),
(13, 5, '商品上架', '/goods/publish', 'goods/GoodsPublishView',    NULL,              2, 'Plus',         2, 1),
(14, 7, '订单下单', '/order/create',  'order/OrderCreateView',     NULL,              2, 'ShoppingCart', 1, 1),
(15, 7, '收货地址', '/order/address', 'order/AddressView',         NULL,              2, 'Location',     3, 1),
(16, 0, '客服管理', '/service/manage', 'service/ServiceManageView', NULL,             2, 'Service',      5, 1);

-- ------------------------------------------------------------
-- 校验
-- ------------------------------------------------------------
SELECT '初始化完成' AS msg,
       (SELECT COUNT(*) FROM `sys_user`) AS user_count,
       (SELECT COUNT(*) FROM `sys_menu`) AS menu_count,
       (SELECT `role` FROM `sys_user` WHERE `username` = 'admin') AS root_role;
