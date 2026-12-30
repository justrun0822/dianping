ALTER TABLE tb_user
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1=正常, 0=已禁用' AFTER role;

ALTER TABLE tb_shop
    ADD COLUMN phone VARCHAR(32) NOT NULL DEFAULT '' COMMENT '联系电话' AFTER open_hours,
    ADD COLUMN description VARCHAR(512) NOT NULL DEFAULT '' COMMENT '商户简介' AFTER phone,
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1=营业中, 0=已下架' AFTER description;

ALTER TABLE tb_shop_type
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1=正常, 0=已禁用' AFTER sort;

ALTER TABLE tb_blog
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '0=待审核, 1=已通过, 2=已驳回' AFTER comments;

CREATE TABLE tb_admin_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    code VARCHAR(64) NOT NULL,
    description VARCHAR(255) NOT NULL DEFAULT '',
    permissions VARCHAR(1024) NOT NULL DEFAULT '["*"]',
    status TINYINT NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE INDEX uk_admin_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tb_admin_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    password VARCHAR(128) NOT NULL,
    real_name VARCHAR(64) NOT NULL,
    avatar VARCHAR(255) NOT NULL DEFAULT '',
    phone VARCHAR(20) NOT NULL DEFAULT '',
    role_id BIGINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE INDEX uk_admin_user_username (username),
    INDEX idx_admin_user_role (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO tb_admin_role (name, code, description, permissions, status) VALUES
    ('超级管理员', 'SUPER_ADMIN', '拥有系统全部管理权限', '["*"]', 1),
    ('运营管理员', 'OPS_ADMIN', '负责商户、优惠券、订单与数据看板管理', '["dashboard","shop","shop:list","shop:type","voucher","order","statistics"]', 1),
    ('内容审核员', 'CONTENT_ADMIN', '负责探店笔记内容审核与用户管理', '["dashboard","user","blog"]', 1);
