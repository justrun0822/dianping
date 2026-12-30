package com.hmdp.dto.admin;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

public final class AdminContentDTOs {

    private AdminContentDTOs() {
    }

    @Data
    @Accessors(chain = true)
    public static class UserView {
        private Long id;
        private String icon;
        private String nickName;
        private String phone;
        private String role;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    @Accessors(chain = true)
    public static class BlogView {
        private Long id;
        private Long userId;
        private String userName;
        private String userIcon;
        private Long shopId;
        private String shopName;
        private String title;
        private String content;
        private String images;
        private Integer liked;
        private Integer comments;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    @Accessors(chain = true)
    public static class OrderView {
        private String id;
        private Long userId;
        private String userName;
        private Long voucherId;
        private String voucherTitle;
        private String shopName;
        private Long payValue;
        private Integer status;
        private Integer orderType;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime payTime;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime useTime;
    }
}
