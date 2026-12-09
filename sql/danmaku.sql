-- ============================================================
-- 弹幕模块建表脚本（danmaku）
-- 执行：mysql -uroot -p < sql/danmaku.sql
-- 要求：MySQL 8.0+
-- 依赖：sql/user.sql、sql/video.sql（需先建 user / video 表）
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `bilibili`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bilibili`;

-- ------------------------------------------------------------
-- 弹幕：挂在视频下，time 是视频内时间点而非真实时间
-- 无 update_time：弹幕不支持编辑
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `danmaku` (
  `id`          BIGINT UNSIGNED NOT NULL COMMENT '弹幕ID',
  `video_id`    BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '发送人ID',
  `content`     VARCHAR(100)    NOT NULL COMMENT '弹幕文本',
  `time`        DECIMAL(10,2)   NOT NULL COMMENT '视频内时间点（秒）',
  `color`       INT             NOT NULL DEFAULT 16777215 COMMENT '颜色，十进制RGB，默认白色',
  `type`        TINYINT         NOT NULL DEFAULT 1 COMMENT '1滚动 2顶部 3底部',
  `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '0隐藏 1正常',
  `create_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `deleted`     TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_video_time` (`video_id`, `time`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='弹幕';
