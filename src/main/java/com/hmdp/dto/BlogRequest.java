package com.hmdp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BlogRequest {
    @NotNull
    private Long shopId;
    @NotBlank @Size(max = 128)
    private String title;
    @NotBlank @Size(max = 4096)
    private String images;
    @NotBlank @Size(max = 10000)
    private String content;
}
