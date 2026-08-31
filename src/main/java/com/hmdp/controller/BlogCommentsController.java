package com.hmdp.controller;


import com.hmdp.dto.BlogCommentRequest;
import com.hmdp.dto.Result;
import com.hmdp.service.IBlogCommentsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/blog-comments")
@RequiredArgsConstructor
public class BlogCommentsController {

    private final IBlogCommentsService blogCommentsService;

    @PostMapping
    public Result saveComment(@Valid @RequestBody BlogCommentRequest request) {
        return blogCommentsService.saveComment(request);
    }
}
