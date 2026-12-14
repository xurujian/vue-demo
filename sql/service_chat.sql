-- 客服升级为多轮实时会话：消息表 + 会话字段（幂等，可重复执行）
-- 执行时必须显式指定 utf8mb4：
--   docker cp service_chat.sql root:/tmp/service_chat.sql
--   docker exec root mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source /tmp/service_chat.sql"
SET NAMES utf8mb4;
USE admin_shop;

-- ============ 会话消息表 ============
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

-- ============ service_ticket 增加会话字段（幂等） ============
SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `service_ticket` ADD COLUMN `need_human` TINYINT DEFAULT 0 COMMENT ''1-需要人工介入 0-机器人接待'' AFTER `status`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_ticket' AND COLUMN_NAME = 'need_human');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `service_ticket` ADD COLUMN `last_message` VARCHAR(500) DEFAULT NULL COMMENT ''最后一条消息摘要'' AFTER `need_human`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_ticket' AND COLUMN_NAME = 'last_message');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `service_ticket` ADD COLUMN `last_time` DATETIME DEFAULT NULL COMMENT ''最后一条消息时间'' AFTER `last_message`',
  'SELECT 1') FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_ticket' AND COLUMN_NAME = 'last_time');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
