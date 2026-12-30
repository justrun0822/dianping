package com.hmdp.dto.admin;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

public final class AdminShopDTOs {

    private AdminShopDTOs() {
    }

    @Data
    @Accessors(chain = true)
    public static class ShopView {
        private Long id;
        private String images;
        private String name;
        private Long typeId;
        private String typeName;
        /** 0.0 ~ 5.0 评分（数据库 score / 10.0） */
        private Double score;
        private Long avgPrice;
        private String address;
        private String area;
        private Double x;
        private Double y;
        private String phone;
        private String openHours;
        private String description;
        private Integer sold;
        private Integer comments;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    public static class ShopSaveRequest {
        private Long id;
        @NotBlank(message = "商户名称不能为空")
        @Size(max = 128)
        private String name;
        @NotNull(message = "商户分类不能为空")
        private Long typeId;
        @Size(max = 1024)
        private String images;
        @Size(max = 128)
        private String area;
        @NotBlank(message = "详细地址不能为空")
        @Size(max = 255)
        private String address;
        @NotNull @Min(-180) @Max(180)
        private Double x;
        @NotNull @Min(-90) @Max(90)
        private Double y;
        @PositiveOrZero
        private Long avgPrice;
        /** 支持 0~5 小数评分或 0~50 十分制评分，后端统一规范化 */
        @DecimalMin("0.0") @DecimalMax("50.0")
        private Double score;
        @Size(max = 32)
        private String openHours;
        @Size(max = 32)
        private String phone;
        @Size(max = 512)
        private String description;
        @Min(0) @Max(1)
        private Integer status;
    }

    @Data
    public static class ShopTypeSaveRequest {
        private Long id;
        @NotBlank(message = "分类名称不能为空")
        @Size(max = 32)
        private String name;
        @Size(max = 255)
        private String icon;
        @Min(1)
        private Integer sort;
        @Min(0) @Max(1)
        private Integer status;
    }
}
