package com.hmdp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Minimal client-controlled fields for publishing a blog comment. */
@Data
public class BlogCommentRequest {

    @NotNull(message = "博客 ID 不能为空")
    private Long blogId;

    private Long parentId = 0L;

    private Long answerId = 0L;

    @NotBlank(message = "评论内容不能为空")
    @Size(max = 255, message = "评论内容不能超过 255 个字符")
    private String content;
}
