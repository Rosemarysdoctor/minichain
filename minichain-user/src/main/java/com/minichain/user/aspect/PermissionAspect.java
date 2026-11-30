package com.minichain.user.aspect;

import com.minichain.common.BizException;
import com.minichain.user.annotation.RequiresPermission;
import com.minichain.user.mapper.SysPermissionMapper;
import com.minichain.user.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * 权限校验切面
 * <p>
 * 从请求头 Authorization 解析 userId -> 查库获取权限编码集合 ->
 * 与注解声明的权限编码比对，无权限则抛出 BizException(403)。
 * <p>
 * 已支持：
 * 1. 超级管理员通配放行：用户拥有 "*" 权限即放行；
 * 2. 前缀匹配：拥有 "purchase:*" 可匹配 "purchase:approve"；
 * 3. 未登录 / token 无效返回 401，无权限返回 403。
 * <p>
 * TODO 扩展点：权限数据加 Redis 缓存，避免每次请求查库。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class PermissionAspect {

    private final SysPermissionMapper permissionMapper;
    private final JwtUtil jwtUtil;

    @Around("@annotation(requiresPermission)")
    public Object around(ProceedingJoinPoint joinPoint, RequiresPermission requiresPermission) throws Throwable {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new BizException("非 Web 请求上下文，无法鉴权");
        }
        HttpServletRequest request = attrs.getRequest();
        String token = request.getHeader("Authorization");
        String rawToken = (token != null && token.startsWith("Bearer ")) ? token.substring(7) : token;

        Long userId = jwtUtil.getUserId(rawToken);
        if (userId == null) {
            throw new BizException(401, "未登录或 token 无效");
        }

        // 查询该用户的权限编码集合
        List<String> permCodes = permissionMapper.selectPermCodesByUserId(userId);
        String required = requiresPermission.value();

        if (!hasPermission(permCodes, required)) {
            throw new BizException(403, "无操作权限: " + required);
        }

        return joinPoint.proceed();
    }

    /**
     * 判断用户是否拥有所需权限：
     * 1. 拥有 "*"（超级管理员）直接放行；
     * 2. 精确匹配；
     * 3. 前缀匹配：拥有的权限以 "xxx:*" 结尾时，可覆盖 "xxx:yyy"。
     */
    private boolean hasPermission(List<String> permCodes, String required) {
        if (permCodes == null || permCodes.isEmpty()) {
            return false;
        }
        for (String owned : permCodes) {
            if ("*".equals(owned) || owned.equals(required)) {
                return true;
            }
            // 前缀匹配：owned = "purchase:*" 覆盖 required = "purchase:approve"
            if (owned.endsWith(":*")) {
                String prefix = owned.substring(0, owned.length() - 2); // "purchase:"
                if (required.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }
}
