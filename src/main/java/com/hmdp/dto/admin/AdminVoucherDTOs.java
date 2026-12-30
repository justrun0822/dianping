package com.hmdp.dto.admin;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

public final class AdminVoucherDTOs {

    private AdminVoucherDTOs() {
    }

    @Data
    @Accessors(chain = true)
    public static class VoucherView {
        private Long id;
        private Long shopId;
        private String shopName;
        private String title;
        private String subTitle;
        private String rules;
        private Long actualValue;
        private Long payValue;
        private Integer type;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    public static class VoucherSaveRequest {
        private Long id;
        @NotNull(message = "适用商户不能为空")
        private Long shopId;
        @NotBlank(message = "优惠券标题不能为空")
        @Size(max = 255)
        private String title;
        @Size(max = 255)
        private String subTitle;
        @Size(max = 1024)
        private String rules;
        @NotNull @Min(1)
        private Long payValue;
        @NotNull @Min(1)
        private Long actualValue;
        private Integer type;
        private Integer status;
        @Min(0)
        private Integer stock;
        private String beginTime;
        private String endTime;
    }

    @Data
    @Accessors(chain = true)
    public static class SeckillView {
        private Long voucherId;
        private Long shopId;
        private String title;
        private String shopName;
        private Long payValue;
        private Long actualValue;
        private String subTitle;
        private String rules;
        private Integer stock;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime beginTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime endTime;
        /** 1=进行中/未开始已启用, 2=已结束, 0=已关闭 */
        private Integer status;
    }

    @Data
    public static class SeckillSaveRequest {
        private Long voucherId;
        @NotNull(message = "适用商户不能为空")
        private Long shopId;
        @NotBlank(message = "活动名称不能为空")
        @Size(max = 255)
        private String title;
        @Size(max = 255)
        private String subTitle;
        @Size(max = 1024)
        private String rules;
        @Min(1)
        private Long payValue;
        @Min(1)
        private Long actualValue;
        @NotNull @Min(0)
        private Integer stock;
        @NotBlank(message = "开始时间不能为空")
        private String beginTime;
        @NotBlank(message = "结束时间不能为空")
        private String endTime;
        private Integer status;
    }
}
