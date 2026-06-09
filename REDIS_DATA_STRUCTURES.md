# 项目 Redis 数据结构应用详解

## 1. 文档说明

本文基于当前项目代码，详细分析以下 Redis 数据结构的真实使用方式：

1. GEO：附近商户搜索。
2. HyperLogLog：每日 UV 统计。
3. Bitmap：用户签到与店铺布隆过滤器。
4. Set：好友共同关注与秒杀一人一单。
5. ZSet：探店博客点赞用户、关注动态收件箱与滚动分页。

本文不仅说明 Redis 命令和数据结构原理，还会说明：

- Redis Key 如何设计；
- 数据在什么时候写入和读取；
- Java API 对应什么 Redis 命令；
- 为什么选择这种数据结构；
- 当前代码的完整调用链；
- 当前实现存在的边界和改进点。

---

## 2. 总体使用情况

| 数据结构 | 业务场景 | Redis Key | Member/Value | Score/Offset |
|---|---|---|---|---|
| GEO | 5 公里内附近商户 | `shop:geo:{typeId}` | 店铺 ID | 店铺经纬度 |
| HyperLogLog | 每日独立访客 UV | `uv:{yyyyMMdd}` | 用户 ID 或客户端 IP | 无 |
| Bitmap | 用户按月签到 | `sign:{userId}:{yyyyMM}` | Bit 位 | 当月日期减 1 |
| Bitmap | 店铺 ID 布隆过滤器 | `bloom:shop` | 多个哈希 Bit | 哈希计算出的偏移量 |
| Set | 用户关注列表 | `follows:{userId}` | 被关注用户 ID | 无 |
| Set | 秒杀一人一单资格 | `seckill:order:{voucherId}` | 已下单用户 ID | 无 |
| ZSet | 博客点赞用户 | `blog:liked:{blogId}` | 点赞用户 ID | 点赞时间戳 |
| ZSet | 用户动态收件箱 | `feed:{userId}` | 博客 ID | 博客发布时间戳 |

主要 Key 常量位于：

```text
src/main/java/com/hmdp/utils/RedisConstants.java
```

其中关注 Set、UV 和布隆过滤器的 Key 当前直接定义在各自业务类中，没有全部集中到
`RedisConstants`。

---

# 3. 附近商户与 GEO 搜索

## 3.1 GEO 适合解决什么问题

GEO 用于保存地理位置，并按照给定中心点和半径搜索附近元素，例如：

- 查询当前位置 5 公里内的餐厅；
- 按距离查找附近酒店；
- 计算用户与商户之间的距离；
- 按距离由近到远返回结果。

普通数据库也可以根据经纬度计算距离，但高频计算会产生较大 CPU 和查询压力。
Redis GEO 将位置索引放在内存中，适合承接高频附近搜索。

## 3.2 GEO 的底层结构

Redis GEO 底层基于 **Sorted Set**。

写入经纬度时，Redis 会把二维经纬度通过 GeoHash 编码为一维数值，并将其作为
Sorted Set 的 score 保存：

```text
Key    = shop:geo:1
Member = 店铺 ID
Score  = 经纬度编码后的 GeoHash 数值
```

因此 GEO 具备以下特点：

- 一个 GEO Key 中可以保存多个位置；
- Member 必须唯一，本项目使用店铺 ID；
- 同一个店铺再次写入时会更新位置；
- GEO 可以执行附近搜索、距离计算和位置读取；
- 底层虽然是 ZSet，但业务代码应优先使用 GEO 专用命令。

## 3.3 项目中的 Key 设计

```text
shop:geo:{typeId}
```

示例：

```text
shop:geo:1
shop:geo:2
shop:geo:10
```

项目按店铺类型建立不同的 GEO Key：

```text
shop:geo:1 -> 美食类店铺
shop:geo:2 -> KTV 类店铺
```

这样查询某一类型的附近商户时，只需要搜索对应类型的 GEO 集合，不必搜索全部商户后
再过滤类型。

常量定义：

```text
src/main/java/com/hmdp/utils/RedisConstants.java
```

```java
public static final String SHOP_GEO_KEY = "shop:geo:";
```

## 3.4 GEO 数据初始化

代码位置：

```text
src/test/java/com/hmdp/HmDianPingApplicationTests.java
```

测试方法：

```java
void loadShopDate()
```

处理步骤如下：

1. 从 MySQL 查询所有店铺。
2. 按照 `typeId` 对店铺进行分组。
3. 每种店铺类型生成一个 `shop:geo:{typeId}` Key。
4. 将店铺 ID、经度 `x`、纬度 `y` 批量写入 Redis GEO。

核心代码：

```java
List<Shop> list = shopService.list();

Map<Long, List<Shop>> map = list.stream()
        .collect(Collectors.groupingBy(Shop::getTypeId));

for (Map.Entry<Long, List<Shop>> entry : map.entrySet()) {
    Long typeId = entry.getKey();
    String key = SHOP_GEO_KEY + typeId;

    List<RedisGeoCommands.GeoLocation<String>> locations = new ArrayList<>();
    for (Shop shop : entry.getValue()) {
        locations.add(new RedisGeoCommands.GeoLocation<>(
                shop.getId().toString(),
                new Point(shop.getX(), shop.getY())
        ));
    }
    stringRedisTemplate.opsForGeo().add(key, locations);
}
```

对应 Redis 命令可以理解为：

```redis
GEOADD shop:geo:1 120.149192 30.316078 1
GEOADD shop:geo:1 120.157780 30.310633 5
```

### 当前实现说明

当前 GEO 数据通过测试方法手动批量导入，并不是应用启动时自动加载，也没有在新增或修改
店铺经纬度时同步更新 GEO。

因此：

- 首次使用前需要执行 `loadShopDate()`；
- 新增店铺后需要把新店铺加入对应 GEO Key；
- 店铺修改类型时，需要从旧类型 Key 删除，再加入新类型 Key；
- 店铺经纬度变化时，需要重新执行 GEOADD 更新位置；
- 删除店铺时，需要执行 ZREM 删除对应 Member。

生产项目通常会把这些操作放到店铺新增、修改和删除的业务事务之后执行，或者通过消息队列
异步同步 Redis GEO 索引。

## 3.5 查询附近商户

接口入口：

```text
src/main/java/com/hmdp/controller/ShopController.java
```

请求示例：

```http
GET /shop/of/type?typeId=1&current=1&x=120.15&y=30.31
```

业务实现：

```text
src/main/java/com/hmdp/service/impl/ShopServiceImpl.java
```

核心代码：

```java
GeoResults<RedisGeoCommands.GeoLocation<String>> results =
        stringRedisTemplate.opsForGeo().search(
                key,
                GeoReference.fromCoordinate(x, y),
                new Distance(5000),
                RedisGeoCommands.GeoSearchCommandArgs
                        .newGeoSearchArgs()
                        .includeDistance()
                        .limit(end));
```

参数说明：

| 参数 | 作用 |
|---|---|
| `key` | 当前店铺类型的 GEO Key |
| `GeoReference.fromCoordinate(x, y)` | 使用用户经纬度作为搜索中心 |
| `new Distance(5000)` | 搜索 5000 米范围内的店铺 |
| `includeDistance()` | 返回每家店与用户之间的距离 |
| `limit(end)` | 最多读取当前页结束位置所需的数据 |

大致对应 Redis 命令：

```redis
GEOSEARCH shop:geo:1
FROM LONLAT 120.15 30.31
BYRADIUS 5000 m
WITHDIST
COUNT 10
```

## 3.6 GEO 分页过程

假设每页 5 条，查询第 2 页：

```java
from = (2 - 1) * 5; // 5
end = 2 * 5;       // 10
```

处理过程：

1. Redis 查询前 10 个附近店铺。
2. Java 使用 `skip(5)` 跳过第一页。
3. 获取第二页店铺 ID 和距离。
4. 根据店铺 ID 批量查询 MySQL，获得完整店铺信息。
5. 使用 MySQL `FIELD` 函数保持 Redis 返回的 ID 顺序。
6. 将 Redis 返回的距离写入 `Shop.distance`。

MySQL 查询：

```sql
SELECT *
FROM tb_shop
WHERE id IN (...)
ORDER BY FIELD(id, ...);
```

这种设计体现了：

```text
Redis GEO：负责位置筛选、距离计算
MySQL：负责保存并返回完整店铺数据
```

## 3.7 当前 GEO 实现的注意点

当前 `GeoSearchCommandArgs` 没有显式调用：

```java
.sortAscending()
```

Redis GEOSEARCH 在未指定 `ASC` 或 `DESC` 时，不保证结果严格按照距离排序。因此当前代码
虽然使用 `FIELD` 保留了 Redis 返回顺序，但该顺序不一定是“由近到远”。

如果业务要求距离升序，应改为：

```java
RedisGeoCommands.GeoSearchCommandArgs
        .newGeoSearchArgs()
        .includeDistance()
        .sortAscending()
        .limit(end)
```

此外，这种“查询前 end 条再 skip”的分页方式适合页数较浅的场景。页数越深，Redis 每次
需要读取的数据越多。附近商户通常只浏览前几页，因此实践中可以接受。

---

# 4. UV 统计与 HyperLogLog

## 4.1 PV 和 UV 的区别

| 指标 | 含义 | 示例 |
|---|---|---|
| PV | Page View，页面或接口被访问的总次数 | 同一用户访问 10 次，PV 增加 10 |
| UV | Unique Visitor，独立访客数量 | 同一用户访问 10 次，UV 只增加 1 |

如果用普通 Set 保存所有访客 ID，可以精确去重：

```redis
SADD uv:20260609 user:1001
SCARD uv:20260609
```

但当每天有数百万或上亿访客时，Set 需要保存每个完整 ID，占用大量内存。

## 4.2 HyperLogLog 原理

HyperLogLog 是一种用于估算基数的概率数据结构。

所谓基数，就是集合中不重复元素的数量：

```text
[A, B, A, C, C] 的基数 = 3
```

HyperLogLog 不保存完整元素，而是：

1. 对元素进行哈希；
2. 根据哈希结果把元素分配到不同桶；
3. 统计哈希二进制中连续零等特征；
4. 根据概率规律估算不重复元素总量。

主要特点：

- 单个 Key 的内存占用非常小，通常约为 12 KB；
- 可以统计非常大的去重数量；
- 标准误差约为 0.81%；
- 不能查询某个具体用户是否存在；
- 不能枚举全部访客；
- 适合允许少量误差的大规模 UV 统计。

## 4.3 项目中的 Key 设计

```text
uv:{yyyyMMdd}
```

示例：

```text
uv:20260609
```

每天单独创建一个 HyperLogLog Key，便于按日期统计 UV。

代码位置：

```text
src/main/java/com/hmdp/service/UvStatisticsService.java
```

## 4.4 访客 ID 的生成

代码位置：

```text
src/main/java/com/hmdp/interceptor/UvStatisticsInterceptor.java
```

项目为登录和未登录用户生成不同的访客标识：

```java
UserDTO user = UserHolder.getUser();
String visitorId = user == null
        ? "ip:" + request.getRemoteAddr()
        : "user:" + user.getId();
```

规则如下：

| 访问者 | visitorId 示例 |
|---|---|
| 已登录用户 | `user:1001` |
| 未登录用户 | `ip:192.168.1.10` |

增加 `user:` 和 `ip:` 前缀可以避免用户 ID 与 IP 字符串发生命名冲突。

### 未登录用户按 IP 统计的局限

- 多个用户通过同一 NAT 出口访问时，可能被算作一个 UV；
- 同一用户 IP 变化时，可能被统计多次；
- 经过 Nginx 或网关后，`getRemoteAddr()` 可能得到代理服务器 IP；
- 生产环境应正确解析可信代理传递的 `X-Forwarded-For`；
- 更精确的匿名访客统计通常使用设备 ID 或长期 Cookie。

## 4.5 自动记录 UV

拦截器注册位置：

```text
src/main/java/com/hmdp/config/MvcConfig.java
```

配置：

```java
registry.addInterceptor(new UvStatisticsInterceptor(uvStatisticsService))
        .addPathPatterns("/**")
        .order(1);
```

这表示项目请求进入 Controller 前，会由拦截器记录访问者。

记录代码：

```java
stringRedisTemplate.opsForHyperLogLog()
        .add(key(LocalDate.now()), visitorId);
```

等价 Redis 命令：

```redis
PFADD uv:20260609 user:1001
```

同一个 visitorId 当天重复执行 PFADD，不会明显增加估算基数。

## 4.6 查询 UV

接口：

```http
GET /user/uv/count
GET /user/uv/count?date=2026-06-09
```

Controller：

```text
src/main/java/com/hmdp/controller/UserController.java
```

查询代码：

```java
Long count = stringRedisTemplate.opsForHyperLogLog()
        .size(key(date));
```

等价 Redis 命令：

```redis
PFCOUNT uv:20260609
```

## 4.7 当前 HyperLogLog 实现的注意点

1. `uv:{date}` 当前没有设置过期时间，Key 会一直保留。
2. `/user/uv/count` 当前是普通业务接口，访问该接口本身也会经过 UV 拦截器。
3. HyperLogLog 是近似统计，不能作为计费、结算等必须绝对精确的依据。
4. 当前统计的是项目接口访问 UV，而不是某个具体页面或商户的 UV。
5. 如果需要统计区间 UV，可以用 `PFMERGE` 合并多天临时 Key，再执行 `PFCOUNT`。

区间统计示例：

```redis
PFMERGE uv:temp uv:20260601 uv:20260602 uv:20260603
PFCOUNT uv:temp
```

---

# 5. 用户签到与 Bitmap

## 5.1 Bitmap 是什么

Bitmap 本质上是 Redis String 的按位操作能力。

一个 Bit 只有两种状态：

```text
0 = 未签到
1 = 已签到
```

项目用一个月中的每一天作为一个 Bit：

```text
第 1 天 -> offset 0
第 2 天 -> offset 1
第 3 天 -> offset 2
...
第 31 天 -> offset 30
```

一个用户一个月最多只需要 31 位，约 4 字节。相比每天保存一条签到记录，Bitmap 的空间
效率非常高。

## 5.2 项目中的 Key 设计

```text
sign:{userId}:{yyyyMM}
```

示例：

```text
sign:1001:202606
```

每个用户每个月使用一个独立 Bitmap。

常量位置：

```text
src/main/java/com/hmdp/utils/RedisConstants.java
```

```java
public static final String USER_SIGN_KEY = "sign:";
```

业务代码：

```text
src/main/java/com/hmdp/service/impl/UserServiceImpl.java
```

## 5.3 用户签到

接口：

```http
POST /user/sign
```

核心代码：

```java
LocalDateTime now = LocalDateTime.now();
String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
String key = USER_SIGN_KEY + userId + keySuffix;
int dayOfMonth = now.getDayOfMonth();

stringRedisTemplate.opsForValue()
        .setBit(key, dayOfMonth - 1, true);
```

假设用户 1001 在 2026 年 6 月 9 日签到：

```redis
SETBIT sign:1001:202606 8 1
```

为什么偏移量是 `dayOfMonth - 1`：

```text
Redis Bit 偏移量从 0 开始
日期从 1 开始
所以 9 日对应 offset 8
```

重复签到只是把同一个 Bit 再设置为 1，天然具有幂等性。

## 5.4 统计连续签到天数

接口：

```http
GET /user/sign/count
```

目标是统计用户从今天向前连续签到多少天。

项目先读取本月 1 日到今天的所有 Bit：

```java
List<Long> result = stringRedisTemplate.opsForValue()
        .bitField(key, BitFieldSubCommands.create()
                .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth))
                .valueAt(0));
```

等价 Redis 命令：

```redis
BITFIELD sign:1001:202606 GET u9 0
```

假设今天是 9 日，签到情况如下：

```text
日期：1 2 3 4 5 6 7 8 9
签到：1 1 0 1 1 1 1 1 1
```

读取后得到一个二进制数。今天对应最低有效位，因此可以不断检查最后一位：

```java
while (true) {
    if ((num & 1) == 0) {
        break;
    }
    count++;
    num >>>= 1;
}
```

其中：

- `num & 1`：检查最后一个 Bit；
- 结果为 1：今天或前一天已签到，计数加 1；
- `num >>>= 1`：无符号右移，继续检查前一天；
- 遇到第一个 0：连续签到中断。

上述示例中，9、8、7、6、5、4 日连续签到，因此结果为 6。

## 5.5 Bitmap 的优点

- 占用空间非常小；
- SETBIT 和 GETBIT 时间复杂度接近 O(1)；
- 重复签到天然幂等；
- 可以用 BITCOUNT 统计累计签到天数；
- 可以用 BITFIELD 一次读取连续日期；
- 适合只有“是或否”两种状态的数据。

## 5.6 当前签到实现的边界

当前连续签到只统计本月，不会跨月：

```text
5 月 31 日签到
6 月 1 日签到
```

在 6 月 1 日调用 `signCount()` 时，只会读取 `sign:{userId}:202606`，结果为 1，而不是 2。

如果业务要求跨月连续签到，需要在本月全部连续时继续读取上个月 Bitmap。

## 5.7 项目中 Bitmap 的另一处应用：布隆过滤器

代码位置：

```text
src/main/java/com/hmdp/utils/RedisBloomFilter.java
```

Key：

```text
bloom:shop
```

项目将一个店铺 ID 经过多个哈希计算，得到多个 Bitmap 偏移量：

```java
for (long offset : offsets(value, parameters)) {
    stringRedisTemplate.opsForValue().setBit(key, offset, true);
}
```

查询时检查所有 Bit：

```java
for (long offset : offsets(value, parameters)) {
    if (!Boolean.TRUE.equals(
            stringRedisTemplate.opsForValue().getBit(key, offset))) {
        return false;
    }
}
return true;
```

判断规则：

- 任意一个 Bit 为 0：店铺 ID 一定不存在；
- 所有 Bit 都为 1：店铺 ID可能存在；
- 允许假阳性，不允许假阴性；
- 用于拦截随机无效店铺 ID，降低缓存穿透对数据库的压力。

---

# 6. 好友关注与 Set 应用

## 6.1 Set 的数据特点

Redis Set 是无序且元素唯一的集合，支持：

- 添加元素：SADD；
- 删除元素：SREM；
- 判断成员：SISMEMBER；
- 获取全部成员：SMEMBERS；
- 求交集：SINTER；
- 求并集：SUNION；
- 求差集：SDIFF。

关注关系天然适合用 Set：

```text
一个用户关注的人不能重复
两个用户的关注列表可以求交集
```

## 6.2 项目中的关注 Key

```text
follows:{userId}
```

示例：

```text
follows:1001 = {2001, 2002, 2003}
follows:1002 = {2002, 2003, 2004}
```

含义：

```text
Key    = 当前用户 ID
Member = 当前用户关注的用户 ID
```

代码位置：

```text
src/main/java/com/hmdp/service/impl/FollowServiceImpl.java
```

## 6.3 关注用户

接口：

```http
PUT /follow/{followUserId}/true
```

业务流程：

1. 向 MySQL `tb_follow` 插入关注关系。
2. 数据库保存成功后，将被关注用户 ID 加入 Redis Set。

核心代码：

```java
boolean isSuccess = save(follow);
if (isSuccess) {
    stringRedisTemplate.opsForSet()
            .add("follows:" + userId, followUserId.toString());
}
```

对应 Redis 命令：

```redis
SADD follows:1001 2001
```

Set 元素唯一，因此重复添加同一用户不会产生重复 Member。

## 6.4 取消关注

接口：

```http
PUT /follow/{followUserId}/false
```

业务流程：

1. 从 MySQL 删除关注关系。
2. 删除成功后，从 Redis Set 移除被关注用户 ID。

```java
stringRedisTemplate.opsForSet()
        .remove("follows:" + userId, followUserId.toString());
```

对应 Redis 命令：

```redis
SREM follows:1001 2001
```

## 6.5 查询共同关注

接口：

```http
GET /follow/common/{otherUserId}
```

假设：

```text
当前用户关注：{2001, 2002, 2003}
目标用户关注：{2002, 2003, 2004}
```

共同关注就是两个 Set 的交集：

```text
{2002, 2003}
```

代码：

```java
Set<String> intersect = stringRedisTemplate.opsForSet()
        .intersect("follows:" + userId, "follows:" + id);
```

对应 Redis 命令：

```redis
SINTER follows:1001 follows:1002
```

得到共同关注用户 ID 后，再批量查询 MySQL，返回用户昵称和头像等完整信息。

## 6.6 为什么不用 List

如果使用 Redis List：

- 可能保存重复用户；
- 判断是否关注需要线性扫描；
- 两个关注列表求交集不方便；
- 需要在 Java 中读取全部数据后再计算。

Set 原生提供去重和集合运算，更符合关注关系模型。

## 6.7 当前关注 Set 的一致性问题

当前代码采用：

```text
先更新 MySQL，再更新 Redis Set
```

如果 MySQL 更新成功但 Redis 操作失败，会出现短暂不一致：

- `isFollow()` 查询 MySQL，结果仍然正确；
- `followCommons()` 依赖 Redis Set，可能返回旧结果。

当前关注 Set：

- 没有设置 TTL；
- 没有自动全量初始化逻辑；
- 没有缓存缺失时从数据库重建的逻辑；
- 没有使用消息队列或重试保证同步成功。

更稳妥的方案是把 MySQL 作为数据源，在 Redis 更新失败时记录重试任务，或者在共同关注
查询发现 Key 不存在时从数据库重建 Set。

## 6.8 Set 的另一处应用：秒杀一人一单

Key：

```text
seckill:order:{voucherId}
```

Member：

```text
已经成功预占该优惠券的用户 ID
```

应用启动时，`SeckillDataInitializer` 会把数据库已有订单同步到 Set：

```java
stringRedisTemplate.opsForSet().add(
        "seckill:order:" + order.getVoucherId(),
        order.getUserId().toString());
```

秒杀 Lua 脚本使用 SISMEMBER 判断重复下单：

```lua
if redis.call('sismember', orderKey, userId) == 1 then
    return 2
end
```

预扣成功后加入集合：

```lua
redis.call('sadd', orderKey, userId)
```

这利用了 Set 的唯一性，实现 Redis 层面的一人一单资格判断。

---

# 7. 达人探店、点赞与 ZSet

## 7.1 ZSet 的数据特点

Redis ZSet 是“有序且元素唯一”的集合。

每个元素包含：

```text
Member：唯一成员
Score：用于排序的分数
```

ZSet 适用于：

- 排行榜；
- 按时间排序；
- 延迟任务；
- 滚动分页；
- 带顺序的去重列表。

项目中 ZSet 实际承担两个不同业务：

1. 保存一篇博客的点赞用户及点赞时间；
2. 保存用户关注动态收件箱，并按发布时间滚动分页。

## 7.2 博客点赞 ZSet

Key：

```text
blog:liked:{blogId}
```

数据模型：

```text
Member = 点赞用户 ID
Score  = 点赞时间戳
```

示例：

```redis
ZADD blog:liked:100 1717900000000 1001
ZADD blog:liked:100 1717900001000 1002
```

代码位置：

```text
src/main/java/com/hmdp/service/impl/BlogServiceImpl.java
```

### 点赞状态判断

```java
Double score = stringRedisTemplate.opsForZSet()
        .score(key, userId.toString());
```

对应 Redis 命令：

```redis
ZSCORE blog:liked:100 1001
```

返回值：

- `null`：用户未点赞；
- 非空：用户已点赞，值为点赞时间戳。

### 点赞

项目先更新 MySQL 博客点赞总数：

```sql
UPDATE tb_blog
SET liked = liked + 1
WHERE id = ?;
```

成功后写入 ZSet：

```java
stringRedisTemplate.opsForZSet().add(
        key,
        userId.toString(),
        System.currentTimeMillis());
```

### 取消点赞

项目先执行：

```sql
UPDATE tb_blog
SET liked = liked - 1
WHERE id = ?;
```

成功后删除 ZSet Member：

```java
stringRedisTemplate.opsForZSet()
        .remove(key, userId.toString());
```

对应 Redis 命令：

```redis
ZREM blog:liked:100 1001
```

## 7.3 查询点赞用户

接口：

```http
GET /blog/likes/{blogId}
```

当前代码：

```java
Set<String> top5 = stringRedisTemplate.opsForZSet()
        .range(key, 0, 4);
```

对应：

```redis
ZRANGE blog:liked:100 0 4
```

由于 score 是点赞时间戳，`ZRANGE` 按 score 从小到大返回，因此当前代码获取的是：

```text
最早点赞的 5 个用户
```

它不是按“点赞数量”排列的用户排行榜。如果希望获取最近点赞的 5 个用户，应使用：

```java
reverseRange(key, 0, 4)
```

对应：

```redis
ZREVRANGE blog:liked:100 0 4
```

## 7.4 热门博客排行榜的真实实现

接口：

```http
GET /blog/hot?current=1
```

当前热门博客并不是直接从 Redis ZSet 查询，而是从 MySQL 按博客的 `liked` 字段倒序分页：

```java
Page<Blog> page = query()
        .orderByDesc("liked")
        .page(...);
```

因此项目的实际职责划分是：

```text
MySQL tb_blog.liked：
保存每篇博客的点赞总数，并负责热门博客排序。

Redis blog:liked:{blogId}：
保存具体哪些用户点过赞，以及点赞时间。
```

所以将当前实现描述成“Redis ZSet 实现博客点赞数排行榜”并不完全准确。更准确的说法是：

> 项目使用 ZSet 保存博客的点赞用户，以用户 ID 为 Member、点赞时间戳为 Score，实现
> 点赞状态判断和按点赞时间查询用户；博客热度排序目前由 MySQL 的 liked 字段完成。

如果要完全使用 Redis 实现全站博客热度排行榜，可以另外设计：

```text
Key    = blog:rank
Member = blogId
Score  = likedCount
```

点赞时执行：

```redis
ZINCRBY blog:rank 1 100
```

取消点赞时执行：

```redis
ZINCRBY blog:rank -1 100
```

查询排行榜：

```redis
ZREVRANGE blog:rank 0 9 WITHSCORES
```

这属于可扩展方案，当前项目尚未实现。

## 7.5 关注动态 Feed

项目使用推模式构建关注动态：

```text
达人发布博客
    -> 查询该达人的所有粉丝
    -> 把博客 ID 推送到每个粉丝的 Redis 收件箱
```

收件箱 Key：

```text
feed:{userId}
```

数据模型：

```text
Member = 博客 ID
Score  = 发布时间戳
```

代码位置：

```text
src/main/java/com/hmdp/service/impl/BlogServiceImpl.java
```

发布博客后：

```java
for (Follow follow : follows) {
    Long fanUserId = follow.getUserId();
    String key = FEED_KEY + fanUserId;
    stringRedisTemplate.opsForZSet().add(
            key,
            blog.getId().toString(),
            System.currentTimeMillis());
}
```

对应 Redis 命令：

```redis
ZADD feed:1001 1717900000000 5001
```

## 7.6 Feed 滚动分页

接口：

```http
GET /blog/of/follow?lastId={上次最小时间戳}&offset={同时间戳偏移量}
```

查询代码：

```java
Set<ZSetOperations.TypedTuple<String>> typedTuples =
        stringRedisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(
                        key,
                        0,
                        max,
                        offset,
                        2);
```

等价 Redis 命令：

```redis
ZREVRANGEBYSCORE feed:1001 max 0
WITHSCORES
LIMIT offset 2
```

参数含义：

| 参数 | 作用 |
|---|---|
| `max` | 本次允许读取的最大时间戳 |
| `offset` | 跳过与上次最小时间戳相同的若干条数据 |
| `2` | 每页读取 2 条动态 |
| `WITHSCORES` | 同时返回博客 ID 和发布时间戳 |

为什么不能简单使用页码分页：

- 用户不断收到新动态；
- 新数据会插入 ZSet 头部；
- 页码偏移会变化；
- 容易重复读取或漏读动态。

滚动分页使用上一页最后一条数据的时间戳作为下一页边界，新数据插入不会改变已经读取过的
时间范围。

### 为什么还需要 offset

不同博客可能具有完全相同的毫秒时间戳。

假设上一页最后两条数据：

```text
blog:5001 score=1717900000000
blog:5002 score=1717900000000
```

下一页仍然以 `1717900000000` 为最大 score。如果只传时间戳，这两条可能再次出现。
因此需要记录已经读取了多少条相同 score 的数据，并通过 offset 跳过。

返回对象 `ScrollResult` 包含：

```text
list    -> 本页博客
minTime -> 本页最小时间戳，下一页作为 max
offset  -> 最小时间戳对应的累计偏移量
```

## 7.7 ZSet 当前实现的注意点

### 点赞总数与点赞用户是双写

一次点赞同时更新：

```text
MySQL tb_blog.liked
Redis blog:liked:{blogId}
```

如果 MySQL 成功、Redis 失败，会出现：

- 热门博客点赞数增加；
- 当前用户的 Redis 点赞状态仍显示未点赞。

当前代码没有事务消息或重试机制保证二者最终一致。

### Feed 采用推模式

优点：

- 粉丝读取动态时速度快；
- 不需要临时聚合所有关注作者的博客。

缺点：

- 大 V 发布一篇博客时，需要向大量粉丝写入 Feed；
- 粉丝数量非常大时写放大明显；
- 当前代码在 Java 循环中逐个写 Redis，粉丝很多时效率较低。

可选优化：

- 普通用户使用推模式；
- 大 V 使用拉模式；
- 采用推拉结合；
- 使用 Pipeline 批量写入；
- 使用消息队列异步分发动态；
- 定期裁剪过旧 Feed 数据，控制 ZSet 大小。

---

# 8. 五种结构的选择对比

| 数据结构 | 是否精确 | 是否保存成员 | 是否有序 | 典型业务 |
|---|---|---|---|---|
| GEO | 距离计算为地理近似 | 保存位置 Member | 可按距离排序 | 附近商户 |
| HyperLogLog | 近似统计 | 不可枚举原始成员 | 否 | 百万级 UV |
| Bitmap | 精确 Bit 状态 | 保存 0/1 状态 | 按偏移量定位 | 签到、布隆过滤器 |
| Set | 精确 | 保存唯一成员 | 无序 | 关注关系、共同关注 |
| ZSet | 精确 | 保存唯一成员 | 按 score 有序 | 点赞时间、排行榜、Feed |

选择原则：

```text
需要地理位置搜索       -> GEO
只关心海量去重数量     -> HyperLogLog
大量二值状态           -> Bitmap
唯一成员和集合运算     -> Set
唯一成员并且需要排序   -> ZSet
```

---

# 9. 核心文件汇总

| 功能 | 文件 |
|---|---|
| Redis Key 常量 | `src/main/java/com/hmdp/utils/RedisConstants.java` |
| GEO 数据初始化 | `src/test/java/com/hmdp/HmDianPingApplicationTests.java` |
| GEO 附近商户查询 | `src/main/java/com/hmdp/service/impl/ShopServiceImpl.java` |
| 店铺查询接口 | `src/main/java/com/hmdp/controller/ShopController.java` |
| UV 统计服务 | `src/main/java/com/hmdp/service/UvStatisticsService.java` |
| UV 请求拦截器 | `src/main/java/com/hmdp/interceptor/UvStatisticsInterceptor.java` |
| UV 拦截器配置 | `src/main/java/com/hmdp/config/MvcConfig.java` |
| UV 查询接口 | `src/main/java/com/hmdp/controller/UserController.java` |
| 用户签到 Bitmap | `src/main/java/com/hmdp/service/impl/UserServiceImpl.java` |
| 店铺布隆过滤器 | `src/main/java/com/hmdp/utils/RedisBloomFilter.java` |
| 关注 Set | `src/main/java/com/hmdp/service/impl/FollowServiceImpl.java` |
| 关注接口 | `src/main/java/com/hmdp/controller/FollowController.java` |
| 秒杀 Set 初始化 | `src/main/java/com/hmdp/config/SeckillDataInitializer.java` |
| 秒杀资格判断 | `src/main/resources/seckill.lua` |
| 博客点赞和 Feed ZSet | `src/main/java/com/hmdp/service/impl/BlogServiceImpl.java` |
| 博客接口 | `src/main/java/com/hmdp/controller/BlogController.java` |

---

# 10. 面试总结

项目根据不同业务的数据特征选择 Redis 数据结构：

> 附近商户使用 GEO。项目按店铺类型建立 `shop:geo:{typeId}` 索引，以店铺 ID 为
> Member、经纬度为位置，查询时通过 GEOSEARCH 搜索用户 5 公里内的店铺，再批量查询
> MySQL 获取完整店铺信息。
>
> 每日 UV 使用 HyperLogLog。请求拦截器将登录用户 ID或未登录用户 IP 作为访客标识，
> 通过 PFADD 写入 `uv:{date}`，通过 PFCOUNT 估算当天独立访客数量，以少量误差换取
> 固定且很低的内存占用。
>
> 用户签到使用 Bitmap。每个用户每月使用一个 `sign:{userId}:{yyyyMM}` Key，将日期
> 减 1 作为 Bit 偏移量；签到使用 SETBIT，连续签到统计使用 BITFIELD 读取本月截至今天
> 的位段，再通过位运算从最低位向前统计连续的 1。
>
> 好友关注使用 Set。每个用户的关注列表保存在 `follows:{userId}`，关注和取关分别使用
> SADD、SREM，共同关注直接通过 SINTER 求两个关注集合的交集。秒杀模块也使用 Set
> 保存每张优惠券的已下单用户，通过 SISMEMBER 实现 Redis 层面的一人一单判断。
>
> 探店业务使用 ZSet 保存点赞用户和关注动态。`blog:liked:{blogId}` 以用户 ID 为
> Member、点赞时间为 Score，用于判断点赞状态并按时间查询点赞用户；`feed:{userId}`
> 以博客 ID 为 Member、发布时间为 Score，通过 ZREVRANGEBYSCORE 实现关注动态的
> 时间线和滚动分页。当前热门博客总榜仍由 MySQL liked 字段排序，并非 Redis ZSet
> 排行榜。
