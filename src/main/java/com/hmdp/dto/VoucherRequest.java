package com.hmdp.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class VoucherRequest {
    @NotNull
    private Long shopId;
    @NotBlank @Size(max = 128)
    private String title;
    @Size(max = 255)
    private String subTitle;
    @NotBlank @Size(max = 2048)
    private String rules;
    @NotNull @Min(1)
    private Long payValue;
    @NotNull @Min(1)
    private Long actualValue;
    @NotNull @Min(0)
    private Integer type;
    @Min(0)
    private Integer stock;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
}
