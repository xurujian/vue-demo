-- 手机号注册与唯一约束（幂等）
SET NAMES utf8mb4;
USE admin_shop;

-- 保留重复账号，只清空后续重复手机号，避免建唯一索引时丢失用户数据
UPDATE `sys_user` u2
JOIN `sys_user` u1
  ON u1.`phone` = u2.`phone`
 AND u1.`id` < u2.`id`
SET u2.`phone` = NULL
WHERE u2.`phone` IS NOT NULL
  AND u2.`phone` <> '';

SET @phoneIndexExists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND INDEX_NAME = 'uk_sys_user_phone'
);
SET @createPhoneIndex = IF(
  @phoneIndexExists = 0,
  'ALTER TABLE `sys_user` ADD UNIQUE KEY `uk_sys_user_phone` (`phone`)',
  'SELECT 1'
);
PREPARE stmt FROM @createPhoneIndex;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @emailColumnExists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND COLUMN_NAME = 'email'
);
SET @createEmailColumn = IF(
  @emailColumnExists = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `email` VARCHAR(100) DEFAULT NULL',
  'SELECT 1'
);
PREPARE stmt FROM @createEmailColumn;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @emailIndexExists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND INDEX_NAME = 'uk_sys_user_email'
);
SET @createEmailIndex = IF(
  @emailIndexExists = 0,
  'ALTER TABLE `sys_user` ADD UNIQUE KEY `uk_sys_user_email` (`email`)',
  'SELECT 1'
);
PREPARE stmt FROM @createEmailIndex;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @usernameIndexExists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND INDEX_NAME = 'uk_sys_user_username'
);
SET @createUsernameIndex = IF(
  @usernameIndexExists = 0,
  'ALTER TABLE `sys_user` ADD UNIQUE KEY `uk_sys_user_username` (`username`)',
  'SELECT 1'
);
PREPARE stmt FROM @createUsernameIndex;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
