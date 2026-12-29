-- 休闲游戏菜单（幂等，可重复执行）
SET NAMES utf8mb4;
USE admin_shop;

-- 20：休闲游戏目录
-- 21：抓鬼试炼
-- 22：火柴人格斗
-- 23：贪吃蛇
-- 24：俄罗斯方块
-- 25：扫雷
-- 26：象棋对局
REPLACE INTO `sys_menu`
(`id`, `parent_id`, `menu_name`, `path`, `component`, `perms`, `type`, `icon`, `sort`, `status`)
VALUES
    (20, 0, '休闲游戏', '/jiping', NULL, NULL, 1, 'MagicStick', 6, 1),
    (21, 20, '抓鬼试炼', '/jiping/jiping', 'jiping/jiping', NULL, 2, 'Aim', 1, 1),
    (22, 20, '火柴人格斗', '/game/stick-fight', 'game/StickFightView', NULL, 2, 'Lightning', 2, 1),
    (23, 20, '贪吃蛇', '/game/snake', 'game/SnakeView', NULL, 2, 'ForkSpoon', 3, 1),
    (24, 20, '俄罗斯方块', '/game/tetris', 'game/TetrisView', NULL, 2, 'Grid', 4, 1),
    (25, 20, '扫雷', '/game/minesweeper', 'game/MinesweeperView', NULL, 2, 'Bell', 5, 1),
    (26, 20, '象棋对局', '/game/xiangqi', 'game/XiangqiView', NULL, 2, 'MagicStick', 6, 1);

-- 后台用户直接授权抓鬼和火柴人，父目录会由后端自动补齐
INSERT IGNORE INTO `sys_user_menu` (`user_id`, `menu_id`)
SELECT u.`id`, m.`id`
FROM `sys_user` u
         JOIN `sys_menu` m ON m.`id` IN (21, 22, 23, 24, 25, 26)
WHERE u.`role` = 'ADMIN';

-- 普通用户不需要 sys_user_menu，后端会按游戏白名单展示休闲游戏目录
SELECT `id`, `menu_name`, `path`, `status`
FROM `sys_menu`
WHERE `id` IN (20, 21, 22, 23, 24, 25, 26)
ORDER BY `id`;
