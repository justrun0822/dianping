-- Secondary indexes for high-frequency C-end and Admin queries.
CREATE INDEX idx_blog_comments_blog_time ON tb_blog_comments (blog_id, create_time, id);
CREATE INDEX idx_blog_shop_status_liked ON tb_blog (shop_id, status, liked, create_time);
CREATE INDEX idx_blog_status_time ON tb_blog (status, create_time);
CREATE INDEX idx_voucher_order_time_id ON tb_voucher_order (create_time, id);
CREATE INDEX idx_voucher_order_status_time ON tb_voucher_order (status, create_time);
CREATE INDEX idx_voucher_order_voucher ON tb_voucher_order (voucher_id);
CREATE INDEX idx_user_create_time ON tb_user (create_time);
CREATE INDEX idx_shop_type_status ON tb_shop (type_id, status);
CREATE INDEX idx_shop_create_time ON tb_shop (create_time);
