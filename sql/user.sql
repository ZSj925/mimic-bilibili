# 建库
CREATE DATABASE IF NOT EXISTS `bilibili`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
USE `bilibili`;

# 创建user表
CREATE TABLE `user` (
                        `id`          BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
                        `username`    VARCHAR(32)     NOT NULL COMMENT '登录名/手机号',
                        `password`    CHAR(60)        NOT NULL COMMENT 'BCrypt 密文',
                        `nickname`    VARCHAR(32)     NOT NULL COMMENT '昵称',
                        `avatar`      VARCHAR(512)    NOT NULL DEFAULT '' COMMENT '头像URL',
                        `signature`   VARCHAR(255)    NOT NULL DEFAULT '' COMMENT '个性签名',
                        `gender`      TINYINT         NOT NULL DEFAULT 0 COMMENT '0保密 1男 2女',
                        `birthday`    DATE            NULL,
                        `level`       TINYINT         NOT NULL DEFAULT 0 COMMENT '0-6级',
                        `coin`        INT             NOT NULL DEFAULT 0 COMMENT '硬币余额',
                        `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '0封禁 1正常',
                        `create_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                        `update_time` DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
                        `deleted`     TINYINT         NOT NULL DEFAULT 0,
                        PRIMARY KEY (`id`),
                        UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';