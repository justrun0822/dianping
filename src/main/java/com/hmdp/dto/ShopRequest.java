package com.hmdp.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ShopRequest {
    private Long id;
    @NotBlank @Size(max = 128)
    private String name;
    @NotNull
    private Long typeId;
    @Size(max = 1024)
    private String images;
    @Size(max = 128)
    private String area;
    @NotBlank @Size(max = 255)
    private String address;
    @NotNull @Min(-180) @Max(180)
    private Double x;
    @NotNull @Min(-90) @Max(90)
    private Double y;
    @PositiveOrZero
    private Long avgPrice;
    @PositiveOrZero
    private Integer sold;
    @PositiveOrZero
    private Integer comments;
    @Min(0) @Max(50)
    private Integer score;
    @Size(max = 32)
    private String openHours;
}
