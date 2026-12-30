UPDATE tb_shop
SET images = REPLACE(images, 'http://p0.meituan.net/', 'https://p0.meituan.net/')
WHERE images LIKE '%http://p0.meituan.net/%';
