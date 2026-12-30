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

    /** 可轮换 Refresh JWT 的服务端会话 Key：login:refresh:{jti}。 */
    public static final String REFRESH_TOKEN_KEY = "login:refresh:";

    /** 按主体批量撤销 Refresh JWT 的时间戳门槛：login:refresh:revoked-before:{scope}:{id}。 */
    public static final String REFRESH_TOKEN_REVOKED_BEFORE_KEY = "login:refresh:revoked-before:";

    /** 开发账号自动提权的互斥锁。 */
    public static final String SECURITY_BOOTSTRAP_ADMIN_LOCK = "security:bootstrap-admin-lock";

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

    /** 递增 ID 计数器前缀：icr:{prefix}:{date}。 */
    public static final String INCREMENT_KEY_PREFIX = "icr:";

    /** 秒杀库存 Key：seckill:stock:{voucherId}。 */
    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String SECKILL_WINDOW_KEY = "seckill:window:";

    /** 秒杀一人一单资格 Key：seckill:order-map:{voucherId}。 */
    public static final String SECKILL_ORDER_MAP_KEY = "seckill:order-map:";

    public static final String SECKILL_RESERVATION_KEY = "seckill:reservation:";

    public static final String SECKILL_PENDING_KEY = "seckill:reservation:pending";

    /** 博客点赞 ZSet Key：blog:liked:{blogId}。 */
    public static final String BLOG_LIKED_KEY = "blog:liked:";

    /** 博客热度榜 ZSet Key。 */
    public static final String BLOG_HOT_RANK_KEY = "blog:hot:rank";

    /** 博客热榜重建锁。 */
    public static final String BLOG_HOT_RANK_REBUILD_LOCK = "lock:blog:hot:rank:rebuild";

    /** 博客热榜基础分。 */
    public static final double BLOG_HOT_BASE_SCORE = 100D;

    /** 博客点赞对热度的权重。 */
    public static final double BLOG_HOT_LIKE_WEIGHT = 10D;

    /** 博客评论对热度的权重。 */
    public static final double BLOG_HOT_COMMENT_WEIGHT = 6D;

    /** 博客新鲜度加分窗口，单位为天。 */
    public static final long BLOG_HOT_RECENCY_WINDOW_DAYS = 30L;

    /** 博客新鲜度加分权重。 */
    public static final double BLOG_HOT_RECENCY_WEIGHT = 1D;

    /** 用户关注动态收件箱 ZSet Key：feed:{userId}。 */
    public static final String FEED_KEY = "feed:";

    /** 用户关注集合 Key：follows:{userId}。 */
    public static final String FOLLOWS_KEY = "follows:";

    /** UV 统计 HyperLogLog Key：uv:{yyyyMMdd}。 */
    public static final String UV_KEY_PREFIX = "uv:";

    /** 店铺布隆过滤器 BitMap Key。 */
    public static final String SHOP_BLOOM_KEY = "bloom:shop";

    /** 店铺布隆过滤器初始化完成标记。 */
    public static final String SHOP_BLOOM_READY_KEY = "bloom:shop:ready";

    /** 店铺布隆过滤器安全重建锁。 */
    public static final String SHOP_BLOOM_REBUILD_LOCK = "lock:bloom:shop:rebuild";

    /** Points concurrent inserts at the temporary Bitmap currently being built. */
    public static final String SHOP_BLOOM_BUILDING_KEY = "bloom:shop:building:key";

    /** 按店铺类型保存 GEO 数据：shop:geo:{typeId}。 */
    public static final String SHOP_GEO_KEY = "shop:geo:";

    public static final String SHOP_GEO_TYPES_KEY = "shop:geo:types";

    public static final String FOLLOW_INDEX_USERS_KEY = "follows:index:users";

    /** 用户签到 Bitmap Key：sign:{userId}:{yyyyMM}。 */
    public static final String USER_SIGN_KEY = "sign:";
}
