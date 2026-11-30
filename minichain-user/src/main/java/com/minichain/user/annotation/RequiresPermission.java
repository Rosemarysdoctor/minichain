package com.minichain.user.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口权限声明，配合 PermissionAspect 使用。
 * <p>
 * 示例：@RequiresPermission("purchase:approve")
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /** 权限编码 */
    String value();
}
