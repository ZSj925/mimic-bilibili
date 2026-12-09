-- ============================================================
-- 互动模块建表脚本（video_like / video_coin / video_favorite）
-- 执行：mysql -uroot -p < sql/interaction.sql
-- 要求：MySQL 8.0+
-- 依赖：sql/user.sql、sql/video.sql（需先建 user / video 表）
--
-- 说明：video 表的 like_count / coin_count / favorite_count 是冗余计数，
--       与这三张关联表同步更新；查询时读 video 表，不做 COUNT(*)。
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `bilibili`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bilibili`;

-- ------------------------------------------------------------
-- 点赞：有行即已点赞，取消时物理删除该行
-- 唯一索引保证重复点赞幂等
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `video_like` (
  `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '点赞人ID',
  `video_id`    BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `create_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_video` (`user_id`, `video_id`),
  KEY `idx_video` (`video_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视频点赞';

-- ------------------------------------------------------------
-- 投币：一个用户对一个视频最多 2 枚，合并成一行记累计数量
-- 不可撤销，所以不做删除，也不加 deleted
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `video_coin` (
  `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '投币人ID',
  `video_id`    BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `coin_count`  TINYINT         NOT NULL DEFAULT 1 COMMENT '该用户对该视频累计投币数，1-2',
  `create_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `update_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_video` (`user_id`, `video_id`),
  KEY `idx_video` (`video_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视频投币';

-- ------------------------------------------------------------
-- 收藏：有行即已收藏，取消时物理删除该行
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `video_favorite` (
  `id`          BIGINT UNSIGNED NOT NULL COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '收藏人ID',
  `video_id`    BIGINT UNSIGNED NOT NULL COMMENT '视频ID',
  `create_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_video` (`user_id`, `video_id`),
  KEY `idx_video` (`video_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='视频收藏';
