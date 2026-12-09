-- ============================================================
-- 评论模块建表脚本（comment）
-- 执行：mysql -uroot -p < sql/comment.sql
-- 要求：MySQL 8.0+
-- 依赖：sql/user.sql、sql/video.sql（需先建 user / video 表）
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `bilibili`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bilibili`;

-- ------------------------------------------------------------
-- 评论：两级结构
--   parent_id = 0        一级评论
--   parent_id = 一级评论id  回复
-- reply_count 只对一级评论有意义，回复恒为 0
-- like_count 为后续评论点赞预留，当前无对应接口
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `comment` (
  `id`               BIGINT UNSIGNED NOT NULL COMMENT '评论ID',
  `video_id`         BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `user_id`          BIGINT UNSIGNED NOT NULL COMMENT '评论人ID',
  `parent_id`        BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父评论ID，0为一级评论',
  `reply_to_user_id` BIGINT UNSIGNED NULL     COMMENT '被回复用户ID，仅回复有值',
  `content`          VARCHAR(500)    NOT NULL COMMENT '评论内容',
  `like_count`       INT             NOT NULL DEFAULT 0 COMMENT '评论点赞数',
  `reply_count`      INT             NOT NULL DEFAULT 0 COMMENT '该评论的回复数',
  `status`           TINYINT         NOT NULL DEFAULT 1 COMMENT '0隐藏 1正常',
  `create_time`      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `deleted`          TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_video_parent_create` (`video_id`, `parent_id`, `create_time`),
  KEY `idx_parent` (`parent_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论';
