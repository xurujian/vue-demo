-- 操作日志表（幂等，可重复执行）
SET NAMES utf8mb4;
USE admin_shop;

CREATE TABLE IF NOT EXISTS `operation_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT DEFAULT NULL COMMENT '操作用户ID',
  `username` VARCHAR(100) DEFAULT NULL COMMENT '操作用户名',
  `module` VARCHAR(50) DEFAULT NULL COMMENT '模块',
  `action` VARCHAR(100) DEFAULT NULL COMMENT '操作动作',
  `method` VARCHAR(10) DEFAULT NULL COMMENT 'HTTP方法',
  `path` VARCHAR(200) DEFAULT NULL COMMENT '请求路径',
  `params` VARCHAR(2000) DEFAULT NULL COMMENT '脱敏请求参数',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
  `message` VARCHAR(500) DEFAULT NULL COMMENT '结果或异常摘要',
  `ip` VARCHAR(50) DEFAULT NULL COMMENT '操作IP',
  `duration_ms` BIGINT DEFAULT NULL COMMENT '耗时毫秒',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_operation_user` (`user_id`),
  KEY `idx_operation_create` (`create_time`),
  KEY `idx_operation_module` (`module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户操作日志';
REPLACE INTO `sys_menu`
  (`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES
  (27, 1, '操作日志', '/system/operation-log', 'system/OperationLogView', 'sys:log:list', 2, 'Document', 2, 1);