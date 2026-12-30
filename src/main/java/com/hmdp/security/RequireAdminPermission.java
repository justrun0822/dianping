package com.hmdp.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enforces fine-grained admin role permissions on /admin/** endpoints.
 * Any listed permission code (or wildcard "*" or parent prefix) grants access.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireAdminPermission {
    String[] value();
}
