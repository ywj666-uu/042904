-- 创建数据库
CREATE DATABASE IF NOT EXISTS silver_guardian DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE silver_guardian;

-- 用户表
CREATE TABLE IF NOT EXISTS `user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username` VARCHAR(50) NOT NULL COMMENT '用户名',
    `password` VARCHAR(255) NOT NULL COMMENT '密码',
    `phone` VARCHAR(20) COMMENT '手机号',
    `email` VARCHAR(100) COMMENT '邮箱',
    `nickname` VARCHAR(50) COMMENT '昵称',
    `avatar` VARCHAR(255) COMMENT '头像URL',
    `age` INT COMMENT '年龄',
    `gender` TINYINT COMMENT '性别：0-未知，1-男，2-女',
    `address` VARCHAR(255) COMMENT '地址',
    `role` TINYINT NOT NULL DEFAULT 1 COMMENT '角色：0-管理员，1-普通用户，2-监护人',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-禁用，1-正常',
    `last_login_time` DATETIME COMMENT '最后登录时间',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_phone` (`phone`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 监护人联系表
CREATE TABLE IF NOT EXISTS `guardian_contact` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `guardian_name` VARCHAR(50) NOT NULL COMMENT '监护人姓名',
    `guardian_phone` VARCHAR(20) NOT NULL COMMENT '监护人手机号',
    `guardian_relation` VARCHAR(20) COMMENT '关系：子女、配偶、朋友等',
    `is_primary` TINYINT NOT NULL DEFAULT 0 COMMENT '是否主要联系人：0-否，1-是',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='监护人联系表';

-- 日记表
CREATE TABLE IF NOT EXISTS `diary` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '日记ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `title` VARCHAR(200) COMMENT '标题',
    `content` TEXT NOT NULL COMMENT '内容',
    `mood` TINYINT COMMENT '心情：0-低落，1-一般，2-开心，3-平静',
    `voice_url` VARCHAR(255) COMMENT '语音日记URL',
    `voice_duration` INT COMMENT '语音时长（秒）',
    `is_public` TINYINT NOT NULL DEFAULT 0 COMMENT '是否公开：0-私有，1-公开',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-隐藏，1-正常',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='日记表';

-- 论坛帖子表
CREATE TABLE IF NOT EXISTS `forum_post` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '帖子ID',
    `user_id` BIGINT NOT NULL COMMENT '发布用户ID',
    `title` VARCHAR(200) NOT NULL COMMENT '标题',
    `content` TEXT NOT NULL COMMENT '内容',
    `category` VARCHAR(50) COMMENT '分类：生活分享、健康咨询、情感交流等',
    `view_count` INT NOT NULL DEFAULT 0 COMMENT '浏览量',
    `like_count` INT NOT NULL DEFAULT 0 COMMENT '点赞数',
    `comment_count` INT NOT NULL DEFAULT 0 COMMENT '评论数',
    `is_top` TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0-否，1-是',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-隐藏，1-正常',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_category` (`category`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='论坛帖子表';

-- 帖子评论表
CREATE TABLE IF NOT EXISTS `forum_comment` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '评论ID',
    `post_id` BIGINT NOT NULL COMMENT '帖子ID',
    `user_id` BIGINT NOT NULL COMMENT '评论用户ID',
    `parent_id` BIGINT DEFAULT 0 COMMENT '父评论ID，0为一级评论',
    `reply_user_id` BIGINT COMMENT '回复用户ID',
    `content` TEXT NOT NULL COMMENT '评论内容',
    `like_count` INT NOT NULL DEFAULT 0 COMMENT '点赞数',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-隐藏，1-正常',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    KEY `idx_post_id` (`post_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_parent_id` (`parent_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子评论表';

-- 情感分析记录表
CREATE TABLE IF NOT EXISTS `emotion_analysis` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `source_type` TINYINT NOT NULL COMMENT '来源类型：1-日记，2-论坛帖子，3-论坛评论，4-语音',
    `source_id` BIGINT NOT NULL COMMENT '来源数据ID',
    `content_type` TINYINT NOT NULL COMMENT '内容类型：1-文本，2-语音',
    `emotion_type` VARCHAR(20) NOT NULL COMMENT '情感类型：positive-积极, negative-消极, neutral-中性',
    `depression_score` DECIMAL(5,4) COMMENT '抑郁倾向得分（0-1）',
    `anxiety_score` DECIMAL(5,4) COMMENT '焦虑倾向得分（0-1）',
    `loneliness_score` DECIMAL(5,4) COMMENT '孤独倾向得分（0-1）',
    `happiness_score` DECIMAL(5,4) COMMENT '幸福得分（0-1）',
    `raw_response` TEXT COMMENT '原始API响应',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '分析时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_source` (`source_type`, `source_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='情感分析记录表';

-- 危机干预预警表
CREATE TABLE IF NOT EXISTS `crisis_alert` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '预警ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `alert_type` TINYINT NOT NULL COMMENT '预警类型：1-抑郁倾向，2-焦虑倾向，3-孤独倾向，4-综合风险',
    `alert_level` TINYINT NOT NULL COMMENT '预警等级：1-轻度，2-中度，3-重度',
    `trigger_source` VARCHAR(50) COMMENT '触发来源：日记ID、帖子ID等',
    `description` TEXT COMMENT '预警描述',
    `emotion_scores` VARCHAR(500) COMMENT '情感得分数组JSON',
    `is_notified` TINYINT NOT NULL DEFAULT 0 COMMENT '是否已通知监护人：0-否，1-是',
    `notified_time` DATETIME COMMENT '通知时间',
    `is_handled` TINYINT NOT NULL DEFAULT 0 COMMENT '是否已处理：0-否，1-是',
    `handled_by` BIGINT COMMENT '处理人ID（管理员）',
    `handled_time` DATETIME COMMENT '处理时间',
    `handle_remark` TEXT COMMENT '处理备注',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-已忽略，1-待处理，2-处理中，3-已处理',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_alert_level` (`alert_level`),
    KEY `idx_status` (`status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='危机干预预警表';

-- 每日情感统计表
CREATE TABLE IF NOT EXISTS `daily_emotion_stat` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '统计ID',
    `user_id` BIGINT NOT NULL COMMENT '用户ID',
    `stat_date` DATE NOT NULL COMMENT '统计日期',
    `avg_depression` DECIMAL(5,4) COMMENT '平均抑郁得分',
    `avg_anxiety` DECIMAL(5,4) COMMENT '平均焦虑得分',
    `avg_loneliness` DECIMAL(5,4) COMMENT '平均孤独得分',
    `avg_happiness` DECIMAL(5,4) COMMENT '平均幸福得分',
    `main_emotion` VARCHAR(20) COMMENT '主要情感倾向',
    `post_count` INT NOT NULL DEFAULT 0 COMMENT '发布内容数量',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_date` (`user_id`, `stat_date`),
    KEY `idx_stat_date` (`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='每日情感统计表';

-- 插入测试数据：管理员账号
INSERT INTO `user` (`username`, `password`, `nickname`, `role`, `status`) VALUES
('admin', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5E', '系统管理员', 0, 1);

-- 插入测试用户
INSERT INTO `user` (`username`, `password`, `phone`, `nickname`, `age`, `gender`, `role`, `status`) VALUES
('laowang', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5E', '13800138001', '王大爷', 72, 1, 1, 1),
('laoli', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5E', '13800138002', '李奶奶', 68, 2, 1, 1);
