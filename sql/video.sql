-- ============================================================
-- 视频模块建表脚本（category / video）
-- 执行：mysql -uroot -p < sql/video.sql
-- 要求：MySQL 8.0+
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `bilibili`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bilibili`;

-- ------------------------------------------------------------
-- 分区：两级结构，parent_id = 0 表示一级分区
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `category` (
  `id`        INT         NOT NULL,
  `parent_id` INT         NOT NULL DEFAULT 0,
  `name`      VARCHAR(32) NOT NULL,
  `sort`      INT         NOT NULL DEFAULT 0,
  `status`    TINYINT     NOT NULL DEFAULT 1 COMMENT '0停用 1启用',
  PRIMARY KEY (`id`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分区';

-- ------------------------------------------------------------
-- 视频
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `video` (
  `id`             BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `user_id`        BIGINT UNSIGNED NOT NULL COMMENT '投稿人ID',
  `category_id`    INT             NOT NULL COMMENT '分区ID',
  `title`          VARCHAR(80)     NOT NULL,
  `cover_url`      VARCHAR(512)    NOT NULL DEFAULT '' COMMENT 'OSS封面URL',
  `video_url`      VARCHAR(512)    NOT NULL COMMENT 'OSS视频URL',
  `description`    VARCHAR(2000)   NOT NULL DEFAULT '',
  `duration`       INT             NOT NULL DEFAULT 0 COMMENT '时长（秒）',
  `play_count`     INT             NOT NULL DEFAULT 0,
  `danmaku_count`  INT             NOT NULL DEFAULT 0,
  `comment_count`  INT             NOT NULL DEFAULT 0,
  `like_count`     INT             NOT NULL DEFAULT 0,
  `coin_count`     INT             NOT NULL DEFAULT 0,
  `favorite_count` INT             NOT NULL DEFAULT 0,
  `status`         TINYINT         NOT NULL DEFAULT 1 COMMENT '0待审核 1已发布 2已下架',
  `create_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `update_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `deleted`        TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_status_create` (`status`, `create_time`),
  KEY `idx_status_play` (`status`, `play_count`),
  KEY `idx_user_status_create` (`user_id`, `status`, `create_time`),
  KEY `idx_category_status_create` (`category_id`, `status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视频';

-- ------------------------------------------------------------
-- 分区种子数据（可重复执行）
-- ------------------------------------------------------------
INSERT INTO `category` (`id`, `parent_id`, `name`, `sort`, `status`) VALUES
(1, 0, '动画', 1, 1),
(11, 1, 'MAD·AMV', 1, 1),
(12, 1, 'MMD·3D', 2, 1),
(4, 0, '游戏', 2, 1),
(41, 4, '单机游戏', 1, 1),
(42, 4, '电子竞技', 2, 1)
ON DUPLICATE KEY UPDATE
  `parent_id` = VALUES(`parent_id`),
  `name` = VALUES(`name`),
  `sort` = VALUES(`sort`),
  `status` = VALUES(`status`);
