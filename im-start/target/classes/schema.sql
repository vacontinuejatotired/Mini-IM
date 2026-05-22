-- Mini-IM 数据库初始化脚本
-- 在首次启动前执行，或由 Spring Boot 自动执行

CREATE DATABASE IF NOT EXISTS mini_im
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE mini_im;

-- 用户表
CREATE TABLE IF NOT EXISTS `user` (
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
    `username` VARCHAR(50) NOT NULL,
    `password` VARCHAR(64) NOT NULL COMMENT 'MD5 加密',
    `nickname` VARCHAR(50),
    `avatar` VARCHAR(255),
    `created_at` DATETIME DEFAULT NOW(),
    `updated_at` DATETIME DEFAULT NOW() ON UPDATE NOW(),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 消息表
CREATE TABLE IF NOT EXISTS `message` (
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
    `msg_id` VARCHAR(36) NOT NULL COMMENT '客户端 UUID',
    `session_key` VARCHAR(60) NOT NULL COMMENT '会话标识 min_uid_max_uid',
    `from_uid` BIGINT NOT NULL,
    `to_uid` BIGINT NOT NULL,
    `seq_id` BIGINT NOT NULL COMMENT '会话内递增序号',
    `content` TEXT,
    `content_type` TINYINT DEFAULT 0 COMMENT '0=JSON, 1=Protobuf',
    `status` TINYINT DEFAULT 0 COMMENT '0=正常, 1=已撤回',
    `is_read` TINYINT DEFAULT 0,
    `created_at` DATETIME(3) DEFAULT NOW(3),
    UNIQUE KEY `uk_msg` (`session_key`, `from_uid`, `msg_id`),
    KEY `idx_session_seq` (`session_key`, `seq_id`),
    KEY `idx_to_read` (`to_uid`, `is_read`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
