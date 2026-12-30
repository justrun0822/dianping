package com.hmdp.service.admin;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.admin.AdminContentDTOs;
import com.hmdp.dto.admin.PageResultDTO;
import com.hmdp.entity.Blog;
import com.hmdp.entity.Shop;
import com.hmdp.entity.User;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.BlogCommentsMapper;
import com.hmdp.mapper.BlogMapper;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.mapper.UserMapper;
import com.hmdp.mapper.VoucherMapper;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.utils.RedisConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminContentAndOrderService {

    private final UserMapper userMapper;
    private final BlogMapper blogMapper;
    private final BlogCommentsMapper blogCommentsMapper;
    private final ShopMapper shopMapper;
    private final VoucherMapper voucherMapper;
    private final VoucherOrderMapper voucherOrderMapper;
    private final BlogHotRankService blogHotRankService;
    private final StringRedisTemplate stringRedisTemplate;

    // -------------------- C 端用户管理 --------------------

    public PageResultDTO<AdminContentDTOs.UserView> pageUsers(
            int current, int size, String keyword, Integer status) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        QueryWrapper<User> query = new QueryWrapper<>();
        if (StrUtil.isNotBlank(keyword)) {
            String trimmed = keyword.trim();
            query.and(w -> w.like("nick_name", trimmed).or().like("phone", trimmed));
        }
        if (status != null) {
            query.eq("status", status);
        }
        query.orderByDesc("id");
        Page<User> page = userMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        List<AdminContentDTOs.UserView> records = page.getRecords().stream()
                .map(this::toUserView)
                .collect(Collectors.toList());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public AdminContentDTOs.UserView getUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        return toUserView(user);
    }

    @Transactional
    public void updateUserStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("用户状态仅支持 0（已禁用）或 1（正常）");
        }
        if (userMapper.selectById(id) == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        User patch = new User();
        patch.setId(id);
        patch.setStatus(status);
        userMapper.updateById(patch);
    }

    @Transactional
    public void deleteUser(Long id) {
        if (userMapper.selectById(id) == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        userMapper.deleteById(id);
    }

    // -------------------- 探店笔记管理 --------------------

    public PageResultDTO<AdminContentDTOs.BlogView> pageBlogs(
            int current, int size, String keyword, Integer status) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        QueryWrapper<Blog> query = new QueryWrapper<>();
        if (StrUtil.isNotBlank(keyword)) {
            String trimmed = keyword.trim();
            List<User> matchedUsers = userMapper.selectList(
                    new QueryWrapper<User>().select("id").like("nick_name", trimmed));
            Set<Long> matchedUserIds = matchedUsers.stream().map(User::getId).collect(Collectors.toSet());
            query.and(w -> {
                w.like("title", trimmed);
                if (!matchedUserIds.isEmpty()) {
                    w.or().in("user_id", matchedUserIds);
                }
            });
        }
        if (status != null) {
            query.eq("status", status);
        }
        query.orderByDesc("id");
        Page<Blog> page = blogMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        List<Blog> blogs = page.getRecords();
        if (blogs.isEmpty()) {
            return new PageResultDTO<>(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Set<Long> userIds = blogs.stream().map(Blog::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> shopIds = blogs.stream().map(Blog::getShopId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> users = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectByIds(userIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Shop> shops = shopIds.isEmpty() ? Collections.emptyMap()
                : shopMapper.selectByIds(shopIds).stream()
                        .collect(Collectors.toMap(Shop::getId, Function.identity()));

        List<AdminContentDTOs.BlogView> records = blogs.stream().map(blog -> {
            User author = users.get(blog.getUserId());
            Shop shop = shops.get(blog.getShopId());
            return new AdminContentDTOs.BlogView()
                    .setId(blog.getId())
                    .setUserId(blog.getUserId())
                    .setUserName(author != null ? author.getNickName() : "未知用户")
                    .setUserIcon(author != null ? author.getIcon() : "")
                    .setShopId(blog.getShopId())
                    .setShopName(shop != null ? shop.getName() : "未关联商户")
                    .setTitle(blog.getTitle())
                    .setContent(blog.getContent())
                    .setImages(blog.getImages())
                    .setLiked(blog.getLiked() == null ? 0 : blog.getLiked())
                    .setComments(blog.getComments() == null ? 0 : blog.getComments())
                    .setStatus(blog.getStatus() == null ? 1 : blog.getStatus())
                    .setCreateTime(blog.getCreateTime());
        }).collect(Collectors.toList());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public void updateBlogStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 2) {
            throw new IllegalArgumentException("笔记审核状态仅支持 0（待审核）、1（已通过）或 2（已驳回）");
        }
        if (blogMapper.selectById(id) == null) {
            throw new IllegalArgumentException("笔记不存在");
        }
        blogMapper.updateById(new Blog().setId(id).setStatus(status));
        afterCommit(() -> {
            if (status == 1) {
                blogHotRankService.refreshBlogScore(id);
            } else {
                removeFromCurrentHotRanks(id);
            }
        });
    }

    @Transactional
    public void deleteBlog(Long id) {
        if (blogMapper.selectById(id) == null) {
            throw new IllegalArgumentException("笔记不存在");
        }
        blogCommentsMapper.delete(new QueryWrapper<com.hmdp.entity.BlogComments>().eq("blog_id", id));
        blogMapper.deleteById(id);
        afterCommit(() -> {
            stringRedisTemplate.delete(RedisConstants.BLOG_LIKED_KEY + id);
            removeFromCurrentHotRanks(id);
        });
    }

    // -------------------- 订单管理 --------------------

    public PageResultDTO<AdminContentDTOs.OrderView> pageOrders(
            int current, int size, String keyword, Integer status, Integer type,
            String startDate, String endDate) {
        int safeCurrent = Math.max(1, current);
        int safeSize = Math.min(100, Math.max(1, size));
        QueryWrapper<VoucherOrder> query = new QueryWrapper<>();

        if (StrUtil.isNotBlank(keyword)) {
            String trimmed = keyword.trim();
            List<User> matchedUsers = userMapper.selectList(
                    new QueryWrapper<User>().select("id").like("nick_name", trimmed));
            Set<Long> matchedUserIds = matchedUsers.stream().map(User::getId).collect(Collectors.toSet());
            Long numericId = parseLongOrNull(trimmed);
            query.and(w -> {
                boolean hasCondition = false;
                if (numericId != null) {
                    w.eq("id", numericId);
                    hasCondition = true;
                }
                if (!matchedUserIds.isEmpty()) {
                    if (hasCondition) {
                        w.or().in("user_id", matchedUserIds);
                    } else {
                        w.in("user_id", matchedUserIds);
                    }
                    hasCondition = true;
                }
                if (!hasCondition) {
                    w.apply("1 = 0");
                }
            });
        }
        if (status != null) {
            query.eq("status", status);
        }
        if (type != null) {
            List<Voucher> typedVouchers = voucherMapper.selectList(
                    new QueryWrapper<Voucher>().select("id").eq("type", type));
            Set<Long> voucherIds = typedVouchers.stream().map(Voucher::getId).collect(Collectors.toSet());
            if (voucherIds.isEmpty()) {
                return new PageResultDTO<>(Collections.emptyList(), 0L, safeCurrent, safeSize);
            }
            query.in("voucher_id", voucherIds);
        }
        if (StrUtil.isNotBlank(startDate)) {
            LocalDateTime from = LocalDate.parse(startDate.trim()).atStartOfDay();
            query.ge("create_time", from);
        }
        if (StrUtil.isNotBlank(endDate)) {
            LocalDateTime to = LocalDate.parse(endDate.trim()).atTime(LocalTime.MAX);
            query.le("create_time", to);
        }
        query.orderByDesc("create_time", "id");

        Page<VoucherOrder> page = voucherOrderMapper.selectPage(new Page<>(safeCurrent, safeSize), query);
        List<AdminContentDTOs.OrderView> records = enrichOrders(page.getRecords());
        return new PageResultDTO<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public AdminContentDTOs.OrderView getOrder(Long id) {
        VoucherOrder order = voucherOrderMapper.selectById(id);
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        return enrichOrders(List.of(order)).get(0);
    }

    private List<AdminContentDTOs.OrderView> enrichOrders(List<VoucherOrder> orders) {
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = orders.stream().map(VoucherOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> voucherIds = orders.stream().map(VoucherOrder::getVoucherId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> users = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectByIds(userIds).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Voucher> vouchers = voucherIds.isEmpty() ? Collections.emptyMap()
                : voucherMapper.selectByIds(voucherIds).stream()
                        .collect(Collectors.toMap(Voucher::getId, Function.identity()));
        Set<Long> shopIds = vouchers.values().stream()
                .map(Voucher::getShopId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Shop> shops = shopIds.isEmpty() ? Collections.emptyMap()
                : shopMapper.selectByIds(shopIds).stream()
                        .collect(Collectors.toMap(Shop::getId, Function.identity()));

        return orders.stream().map(order -> {
            User user = users.get(order.getUserId());
            Voucher voucher = vouchers.get(order.getVoucherId());
            Shop shop = voucher == null ? null : shops.get(voucher.getShopId());
            return new AdminContentDTOs.OrderView()
                    .setId(String.valueOf(order.getId()))
                    .setUserId(order.getUserId())
                    .setUserName(user != null ? user.getNickName() : "未知用户")
                    .setVoucherId(order.getVoucherId())
                    .setVoucherTitle(voucher != null ? voucher.getTitle() : "优惠券#" + order.getVoucherId())
                    .setShopName(shop != null ? shop.getName() : "未知商户")
                    .setPayValue(voucher != null && voucher.getPayValue() != null ? voucher.getPayValue() : 0L)
                    .setStatus(order.getStatus() == null ? 1 : order.getStatus())
                    .setOrderType(voucher != null && voucher.getType() != null ? voucher.getType() : 0)
                    .setCreateTime(order.getCreateTime())
                    .setPayTime(order.getPayTime())
                    .setUseTime(order.getUseTime());
        }).collect(Collectors.toList());
    }

    private AdminContentDTOs.UserView toUserView(User user) {
        return new AdminContentDTOs.UserView()
                .setId(user.getId())
                .setIcon(user.getIcon())
                .setNickName(user.getNickName())
                .setPhone(user.getPhone())
                .setRole(user.getRole())
                .setStatus(user.getStatus() == null ? 1 : user.getStatus())
                .setCreateTime(user.getCreateTime());
    }

    private void removeFromCurrentHotRanks(Long blogId) {
        LocalDate today = LocalDate.now();
        String member = blogId.toString();
        stringRedisTemplate.opsForZSet().remove(
                blogHotRankService.rankKey(BlogHotRankService.ResultType.DAY, today), member);
        stringRedisTemplate.opsForZSet().remove(
                blogHotRankService.rankKey(BlogHotRankService.ResultType.WEEK, today), member);
        stringRedisTemplate.opsForZSet().remove(
                blogHotRankService.rankKey(BlogHotRankService.ResultType.MONTH, today), member);
    }

    private Long parseLongOrNull(String raw) {
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            try {
                action.run();
            } catch (RuntimeException e) {
                log.error("Post-commit sync failed in admin content service", e);
            }
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    log.error("Post-commit sync failed in admin content service", e);
                }
            }
        });
    }
}
