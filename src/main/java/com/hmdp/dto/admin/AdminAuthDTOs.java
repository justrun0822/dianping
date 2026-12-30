package com.hmdp.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

public final class AdminAuthDTOs {

    private AdminAuthDTOs() {
    }

    @Data
    public static class LoginRequest {
        @NotBlank(message = "用户名不能为空")
        @Size(max = 64)
        private String username;

        @NotBlank(message = "密码不能为空")
        @Size(max = 128)
        private String password;
    }

    @Data
    public static class AdminInfo {
        private Long id;
        private String username;
        private String name;
        private String avatar;
        private List<String> roles;
        private List<String> permissions;
    }

    @Data
    public static class StatusUpdateRequest {
        @NotNull(message = "状态不能为空")
        private Integer status;
    }
}
