package com.hmdp.utils;

import cn.hutool.core.util.StrUtil;
import com.hmdp.dto.UserDTO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * JWT 的生成、验签、用户信息转换与请求头解析工具。
 *
 * <p>本项目使用 HS256 对 JWT 进行签名。签名只能保证 token 没有被篡改，并不能加密
 * payload，因此 JWT 中只保存恢复登录上下文所需的用户 id、昵称和头像，不应放入手机号、
 * 密码、验证码等敏感信息。
 *
 * <p>该类创建后是无状态且线程安全的：签名密钥、解析器和有效期都在构造阶段完成初始化，
 * 可以作为 Spring 单例供多个请求线程复用。
 */
@Component
public class JwtService {

    /** HTTP Authorization 请求头采用的标准认证方案前缀。 */
    private static final String BEARER_PREFIX = "Bearer ";

    /** JWT 中保存用户昵称的自定义 Claim 名称。 */
    private static final String CLAIM_NICK_NAME = "nickName";

    /** JWT 中保存用户头像地址的自定义 Claim 名称。 */
    private static final String CLAIM_ICON = "icon";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_PRINCIPAL_TYPE = "principalType";

    public static final String PRINCIPAL_USER = "USER";
    public static final String PRINCIPAL_ADMIN = "ADMIN";

    /** HS256 签名与验签共用的对称密钥，由 Base64 配置解码得到。 */
    private final SecretKey signingKey;

    /**
     * JJWT 提供的线程安全解析器。
     *
     * <p>解析器已经预先绑定签名密钥和 issuer，解析时会同时验证签名、签发方和 exp 过期时间。
     */
    private final JwtParser jwtParser;

    /** 当前系统签发 JWT 时写入的 iss，同时也是验签时要求匹配的签发方。 */
    private final String issuer;

    /** access token 有效期，统一换算成毫秒，便于计算 exp。 */
    private final long expirationMillis;

    /**
     * 根据 Spring 配置初始化 JWT 服务。
     *
     * @param base64Secret Base64 编码的 HMAC 密钥，生产环境应通过 JWT_SECRET 注入
     * @param issuer JWT 签发方，用于防止其他系统签发的 token 被本系统接受
     * @param expirationMinutes access token 有效分钟数，必须大于 0
     * @throws IllegalArgumentException 有效期不合法、密钥不是合法 Base64 或密钥强度不足时抛出
     */
    public JwtService(
            @Value("${hmdp.jwt.secret}") String base64Secret,
            @Value("${hmdp.jwt.issuer:hmdp}") String issuer,
            @Value("${hmdp.jwt.expiration-minutes:30}") long expirationMinutes) {
        if (expirationMinutes <= 0) {
            throw new IllegalArgumentException("JWT expiration must be greater than zero");
        }

        // HS256 至少需要 256 bit 密钥；Keys.hmacShaKeyFor 会拒绝长度不足的弱密钥。
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.issuer = issuer;
        this.expirationMillis = TimeUnit.MINUTES.toMillis(expirationMinutes);

        // 解析器构造一次后重复使用，避免每次请求都重新创建验签器。
        this.jwtParser = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .build();
    }

    /**
     * 为登录成功的用户创建 JWT access token。
     *
     * <p>标准 Claims 的用途：
     * <ul>
     *     <li>iss：标识签发系统；</li>
     *     <li>sub：保存用户 id，表示 token 所代表的主体；</li>
     *     <li>jti：本次 token 的唯一编号，用于退出登录黑名单；</li>
     *     <li>iat：签发时间；</li>
     *     <li>exp：强制失效时间。</li>
     * </ul>
     *
     * @param user 已完成手机号验证的登录用户，只应包含必要的公开字段
     * @return 使用 HS256 签名后的三段式 compact JWT
     */
    public String createToken(UserDTO user) {
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + expirationMillis);

        return Jwts.builder()
                .issuer(issuer)
                // 用户 id 使用标准 sub 保存，避免再定义一个重复的 userId Claim。
                .subject(String.valueOf(user.getId()))
                // 每次登录都生成新的 jti，即使同一用户同时登录也能单独注销某一个 token。
                .id(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiration(expiration)
                .claim(CLAIM_NICK_NAME, user.getNickName())
                .claim(CLAIM_ICON, user.getIcon())
                .claim(CLAIM_ROLE, user.getRole() == null ? "USER" : user.getRole())
                .claim(CLAIM_PRINCIPAL_TYPE, StrUtil.isBlank(user.getPrincipalType())
                        ? PRINCIPAL_USER : user.getPrincipalType())
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并验证一个 JWT。
     *
     * <p>只有签名正确、issuer 匹配且尚未过期时才会返回 Claims。调用方不能在验证完成前
     * 信任 payload 中的任何字段。
     *
     * @param token 不包含 Bearer 前缀的 compact JWT
     * @return 已完成完整性和有效期校验的 Claims
     * @throws io.jsonwebtoken.JwtException token 格式错误、签名错误、签发方错误或已过期
     * @throws IllegalArgumentException token 参数为空或不合法
     */
    public Claims parseToken(String token) {
        return jwtParser.parseSignedClaims(token).getPayload();
    }

    /**
     * 将可信 Claims 转换成项目统一使用的当前用户对象。
     *
     * <p>转换结果随后会保存到 UserHolder 的 ThreadLocal 中，只在本次 HTTP 请求内使用。
     *
     * @param claims 由 {@link #parseToken(String)} 验证通过的 Claims
     * @return 可供 Controller 和 Service 读取的精简用户信息
     */
    public UserDTO toUserDTO(Claims claims) {
        UserDTO user = new UserDTO();
        user.setId(Long.valueOf(claims.getSubject()));
        user.setNickName(claims.get(CLAIM_NICK_NAME, String.class));
        user.setIcon(claims.get(CLAIM_ICON, String.class));
        String role = claims.get(CLAIM_ROLE, String.class);
        user.setRole(StrUtil.isBlank(role) ? "USER" : role);
        String principalType = claims.get(CLAIM_PRINCIPAL_TYPE, String.class);
        user.setPrincipalType(StrUtil.isBlank(principalType) ? PRINCIPAL_USER : principalType);
        return user;
    }

    /**
     * 从 Authorization 请求头中提取 compact JWT。
     *
     * <p>标准格式是 {@code Authorization: Bearer <token>}。迁移期间仍兼容旧前端直接发送
     * token 的格式；Bearer 匹配忽略大小写，但返回值始终不包含 Bearer 前缀。
     *
     * @param authorizationHeader 完整的 Authorization 请求头
     * @return compact JWT；请求头为空或 Bearer 后没有内容时返回 null
     */
    public String resolveToken(String authorizationHeader) {
        if (StrUtil.isBlank(authorizationHeader)) {
            return null;
        }
        String value = authorizationHeader.trim();

        // regionMatches(true, ...) 允许 Bearer、bearer 等大小写形式。
        if (value.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            value = value.substring(BEARER_PREFIX.length()).trim();
        }
        return StrUtil.isBlank(value) ? null : value;
    }
}
