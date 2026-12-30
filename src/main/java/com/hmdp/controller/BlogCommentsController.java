package com.hmdp.controller;


import com.hmdp.dto.BlogCommentRequest;
import com.hmdp.dto.Result;
import com.hmdp.service.IBlogCommentsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@Validated
@RestController
@RequestMapping("/blog-comments")
@RequiredArgsConstructor
public class BlogCommentsController {

    private final IBlogCommentsService blogCommentsService;

    @PostMapping
    public Result saveComment(@Valid @RequestBody BlogCommentRequest request) {
        return blogCommentsService.saveComment(request);
    }

    @GetMapping("/blog/{blogId}")
    public Result queryByBlogId(
            @PathVariable("blogId") @Positive Long blogId,
            @RequestParam(value = "current", defaultValue = "1") @Min(1) @Max(500) Integer current) {
        return blogCommentsService.queryByBlogId(blogId, current);
    }
}
