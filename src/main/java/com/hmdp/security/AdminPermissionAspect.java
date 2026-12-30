package com.hmdp.security;

import com.hmdp.dto.admin.AdminAuthDTOs;
import com.hmdp.service.admin.AdminAuthService;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.List;

@Aspect
@Component
@RequiredArgsConstructor
public class AdminPermissionAspect {

    private final AdminAuthService adminAuthService;

    @Before("@within(com.hmdp.security.RequireAdminPermission) || @annotation(com.hmdp.security.RequireAdminPermission)")
    public void checkPermission(JoinPoint joinPoint) {
        RequireAdminPermission requirement = resolveAnnotation(joinPoint);
        if (requirement == null || requirement.value().length == 0) {
            return;
        }
        AdminAuthDTOs.AdminInfo info = adminAuthService.currentAdminInfo();
        List<String> granted = info.getPermissions();
        if (isPermitted(granted, requirement.value())) {
            return;
        }
        throw new SecurityException("缺少所需管理权限: " + String.join(" / ", requirement.value()));
    }

    public boolean isPermitted(List<String> granted, String[] requiredAny) {
        if (granted == null || granted.isEmpty()) {
            return false;
        }
        if (granted.contains("*")) {
            return true;
        }
        for (String req : requiredAny) {
            for (String perm : granted) {
                if (req.equals(perm)) {
                    return true;
                }
                int colon = req.indexOf(':');
                if (colon > 0 && req.substring(0, colon).equals(perm)) {
                    return true;
                }
            }
        }
        return false;
    }

    private RequireAdminPermission resolveAnnotation(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        RequireAdminPermission methodAnnotation = method.getAnnotation(RequireAdminPermission.class);
        if (methodAnnotation != null) {
            return methodAnnotation;
        }
        return joinPoint.getTarget().getClass().getAnnotation(RequireAdminPermission.class);
    }
}
