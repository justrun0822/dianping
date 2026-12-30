package com.hmdp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BlogRequest {
    @NotNull
    @Positive
    private Long shopId;
    @NotBlank @Size(max = 128)
    private String title;
    @NotBlank @Size(max = 2048)
    private String images;
    @NotBlank @Size(max = 2048)
    private String content;
}
