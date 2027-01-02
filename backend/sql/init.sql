-- QuizApp 后端初始化脚本（MySQL 8.0+）
-- 用法（在仓库根目录执行）：
--   mysql -uroot -p < backend/sql/init.sql
--
-- 设计说明：
--   1. 题库 677 题不上后端，仍随 App 离线打包（assets/questions.json + figures/），所以没有 questions 表；
--   2. question_id 与 App 端 Question.id 一致：year * 100 + number（如 2025 年第 1 题 = 202501），
--      类型 BIGINT（手册 04 节草稿写的是 VARCHAR(32)，与代码不符，这里按实际实体改成 BIGINT）；
--   3. t_progress 字段与 Room 的 QuestionProgressEntity 一一对应
--      （answeredCount / wrongCount / lastChosen / lastCorrect / updatedAt），W2 同步可直接落库，不用再改表；
--   4. 时间类字段统一用 BIGINT 毫秒时间戳，与 App 端 Long 对齐，避免时区换算与秒级精度问题；
--   5. W1 只用到 t_user；t_progress / t_favorite 是 W2 同步接口的预留表，已经建到位。

CREATE DATABASE IF NOT EXISTS quizapp DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
USE quizapp;

-- 用户表
CREATE TABLE IF NOT EXISTS t_user (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
    nickname VARCHAR(32) DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户';

-- 答题进度（一题一行；唯一键 (user_id, question_id) 让同步天然幂等，重复上传只覆盖不会长重复行）
CREATE TABLE IF NOT EXISTS t_progress (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    question_id BIGINT NOT NULL COMMENT 'App 端 Question.id：year*100+number',
    answered_count INT NOT NULL DEFAULT 0 COMMENT '累计作答次数',
    wrong_count INT NOT NULL DEFAULT 0 COMMENT '累计答错次数',
    last_chosen TINYINT NOT NULL COMMENT '最近一次所选选项下标 0..3（A..D）',
    last_correct TINYINT(1) NOT NULL DEFAULT 0 COMMENT '最近一次是否答对',
    updated_at BIGINT NOT NULL COMMENT '最近更新时间（毫秒时间戳，与 App 端 updatedAt 对齐）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_question (user_id, question_id),
    KEY idx_user_updated (user_id, updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '答题进度（W2 云同步预留）';

-- 收藏（W2 云同步预留；增量拉取按 (user_id, updated_at)）
CREATE TABLE IF NOT EXISTS t_favorite (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    question_id BIGINT NOT NULL COMMENT 'App 端 Question.id：year*100+number',
    created_at BIGINT NOT NULL COMMENT '收藏时间（毫秒时间戳）',
    updated_at BIGINT NOT NULL COMMENT '最近更新时间（毫秒时间戳，增量拉取用）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_question (user_id, question_id),
    KEY idx_user_updated (user_id, updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '收藏（W2 云同步预留）';
