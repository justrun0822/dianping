package com.hmdp.utils;

/**
 * Redis Key 前缀和默认 TTL。
 *
 * <p>集中管理 Key 可以避免不同业务使用相同名称，也方便通过前缀定位 Redis 数据。
 */
public final class RedisConstants {

    private RedisConstants() {
    }

    // -------------------- 登录认证 --------------------

    /** 短信验证码 Key：login:code:{phone}。 */
    public static final String LOGIN_CODE_KEY = "login:code:";

    /** 短信验证码默认有效期，单位为分钟。 */
    public static final Long LOGIN_CODE_TTL = 2L;

    /** 已注销 JWT 的 jti 黑名单 Key：login:jwt:blacklist:{jti}。 */
    public static final String JWT_BLACKLIST_KEY = "login:jwt:blacklist:";

    // -------------------- 店铺缓存 --------------------

    /**
     * 数据库不存在时的空值缓存时间，单位为分钟。
     *
     * <p>时间应明显短于正常业务缓存，避免数据新增后长期查询不到。
     */
    public static final Long CACHE_NULL_TTL = 2L;

    /** 店铺详情逻辑有效期，调用方当前按分钟使用。 */
    public static final Long CACHE_SHOP_TTL = 30L;

    /** 店铺详情缓存 Key：cache:shop:{shopId}。 */
    public static final String CACHE_SHOP_KEY = "cache:shop:";

    /** 店铺缓存重建锁 Key：lock:shop:{shopId}。 */
    public static final String LOCK_SHOP_KEY = "lock:shop:";

    /** 店铺缓存重建锁租期，单位为秒。 */
    public static final Long LOCK_SHOP_TTL = 10L;

    public static final String CACHE_INVALIDATION_CHANNEL = "cache:invalidate";

    /** 店铺类型列表缓存 Key。 */
    public static final String SHOP_TYPE_KEY = "shop_type:";

    /** 店铺类型列表缓存时间。 */
    public static final Long SHOP_TYPE_LONG = 10L;

    // -------------------- 其他 Redis 业务 --------------------

    /** 秒杀库存 Key：seckill:stock:{voucherId}。 */
    public static final String SECKILL_STOCK_KEY = "seckill:stock:";

    public static final String SECKILL_RESERVATION_KEY = "seckill:reservation:";

    public static final String SECKILL_PENDING_KEY = "seckill:reservation:pending";

    /** 博客点赞 ZSet Key：blog:liked:{blogId}。 */
    public static final String BLOG_LIKED_KEY = "blog:liked:";

    /** 用户关注动态收件箱 ZSet Key：feed:{userId}。 */
    public static final String FEED_KEY = "feed:";

    /** 按店铺类型保存 GEO 数据：shop:geo:{typeId}。 */
    public static final String SHOP_GEO_KEY = "shop:geo:";

    /** 用户签到 Bitmap Key：sign:{userId}:{yyyyMM}。 */
    public static final String USER_SIGN_KEY = "sign:";
}
