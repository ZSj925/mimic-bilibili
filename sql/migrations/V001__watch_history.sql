-- ============================================================
-- V001：观看历史表（P1-1）
--
-- 适用范围：已执行过 sql/user.sql、sql/video.sql 的现有库。
-- 执行方式（仓库根目录）：mysql -uroot -p -e "SOURCE sql/migrations/V001__watch_history.sql"
-- 说明：只新增表，不修改已有表；CREATE TABLE IF NOT EXISTS，可重复执行。
-- ============================================================
SET NAMES utf8mb4;

USE `bilibili`;

CREATE TABLE IF NOT EXISTS `watch_history` (
  `id`               BIGINT UNSIGNED NOT NULL COMMENT '主键',
  `user_id`          BIGINT UNSIGNED NOT NULL COMMENT '观看用户ID',
  `video_id`         BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `progress_seconds` INT             NOT NULL DEFAULT 0 COMMENT '观看进度（秒）',
  `create_time`      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `update_time`      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_video` (`user_id`, `video_id`),
  KEY `idx_user_update` (`user_id`, `update_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='观看历史';
