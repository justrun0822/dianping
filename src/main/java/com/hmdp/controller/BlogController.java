package com.hmdp.controller;


import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.BlogRequest;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Blog;
import com.hmdp.service.BlogHotRankService;
import com.hmdp.service.IBlogService;
import com.hmdp.utils.SystemConstants;
import com.hmdp.utils.UserHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;


@RestController
@RequestMapping("/blog")
@Validated
@RequiredArgsConstructor
public class BlogController {
    private final IBlogService blogService;
    private final BlogHotRankService blogHotRankService;

    @PostMapping
    public Result saveBlog(@Valid @RequestBody BlogRequest request) {
        Blog blog = BeanUtil.copyProperties(request, Blog.class);
        return blogService.saveBlog(blog);
    }

    @PutMapping("/like/{id}")
    public Result likeBlog(@PathVariable("id") Long id) {
        return blogService.updateLike(id);
    }

    @GetMapping("/of/me")
    public Result queryMyBlog(@RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        UserDTO user = UserHolder.getUser();
        Page<Blog> page = blogService.query()
                .eq("user_id", user.getId()).page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }

    @GetMapping("/hot")
    public Result queryHotBlog(@RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        return blogService.queryHotBlog(current);
    }

    @GetMapping("/hot/rank")
    public Result queryHotRank(
            @RequestParam(value = "type", defaultValue = "day")
            @Pattern(regexp = "day|week|month", message = "type 仅支持 day、week 或 month") String type,
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        return blogService.queryBlogHotRank(
                blogHotRankService.rankKey(type, LocalDate.now()), current);
    }

    @GetMapping("/{id}")
    public Result queryById(@PathVariable("id") Long id) {
        return blogService.queryBlogById(id);
    }

    @GetMapping("/likes/{id}")
    public Result queryBlogLikes(@PathVariable("id") Long id) {
        return blogService.queryBlogLikes(id);
    }

    @GetMapping("/of/shop/{shopId}")
    public Result queryBlogOfShop(
            @PathVariable("shopId") @Positive Long shopId,
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        return blogService.queryBlogOfShop(shopId, current);
    }

    @GetMapping("/of/user")
    public Result queryBlogByUserId(
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current,
            @RequestParam("id") Long id) {
        Page<Blog> page = blogService.query()
                .eq("user_id", id)
                .and(w -> w.eq("status", 1).or().isNull("status"))
                .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
        List<Blog> records = page.getRecords();
        return Result.ok(records);
    }

    @GetMapping("/of/follow")
    public Result queryBlogOfFollow(
            @RequestParam("lastId") @Min(0) Long max,
            @RequestParam(value = "offset", defaultValue = "0") @Min(0) Integer offset) {
        return blogService.queryBlogOfFollow(max, offset);
    }
}
