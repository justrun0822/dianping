ALTER TABLE tb_user
    ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'USER' COMMENT 'USER or ADMIN' AFTER icon;

DELETE duplicate_follow
FROM tb_follow duplicate_follow
JOIN tb_follow retained_follow
  ON duplicate_follow.user_id = retained_follow.user_id
 AND duplicate_follow.follow_user_id = retained_follow.follow_user_id
 AND duplicate_follow.id > retained_follow.id;

ALTER TABLE tb_follow
    ADD UNIQUE INDEX uk_follow_user_target (user_id, follow_user_id),
    ADD INDEX idx_follow_target_user (follow_user_id, user_id);

ALTER TABLE tb_blog
    ADD INDEX idx_blog_user_id (user_id, id),
    ADD INDEX idx_blog_liked_id (liked, id);

ALTER TABLE tb_voucher
    ADD INDEX idx_voucher_shop_status (shop_id, status);

CREATE TABLE tb_upload_asset (
    id BIGINT NOT NULL AUTO_INCREMENT,
    owner_user_id BIGINT NOT NULL,
    relative_path VARCHAR(512) NOT NULL,
    content_type VARCHAR(64) NOT NULL,
    file_size BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE INDEX uk_upload_relative_path (relative_path),
    INDEX idx_upload_owner (owner_user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
