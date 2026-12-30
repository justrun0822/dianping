package com.hmdp.dto.admin;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

public final class AdminSystemDTOs {

    private AdminSystemDTOs() {
    }

    @Data
    @Accessors(chain = true)
    public static class AdminAccountView {
        private Long id;
        private String username;
        private String realName;
        private String avatar;
        private Long roleId;
        private String roleName;
        private String phone;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    public static class AdminAccountSaveRequest {
        private Long id;
        @NotBlank(message = "登录账号不能为空")
        @Size(max = 64)
        private String username;
        @NotBlank(message = "真实姓名不能为空")
        @Size(max = 64)
        private String realName;
        @Size(max = 20)
        private String phone;
        @Size(max = 128)
        private String password;
        private Long roleId;
        private String roleName;
        @Min(0) @Max(1)
        private Integer status;
    }

    @Data
    public static class ResetPasswordRequest {
        @NotBlank(message = "新密码不能为空")
        @Size(min = 6, max = 128, message = "密码长度至少 6 位")
        private String newPassword;
    }

    @Data
    @Accessors(chain = true)
    public static class RoleView {
        private Long id;
        private String name;
        private String code;
        private String description;
        private List<String> permissions;
        private Integer status;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime createTime;
    }

    @Data
    public static class RoleSaveRequest {
        private Long id;
        @NotBlank(message = "角色名称不能为空")
        @Size(max = 64)
        private String name;
        @NotBlank(message = "角色编码不能为空")
        @Size(max = 64)
        private String code;
        @Size(max = 255)
        private String description;
        private List<String> permissions;
        @NotNull
        @Min(0) @Max(1)
        private Integer status;
    }
}
