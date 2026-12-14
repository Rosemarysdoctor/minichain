package com.minichain.user.aspect;

import com.minichain.common.BizException;
import com.minichain.user.annotation.RequiresPermission;
import com.minichain.user.mapper.SysPermissionMapper;
import com.minichain.user.util.JwtUtil;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.annotation.Annotation;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * PermissionAspect 权限切面测试
 * 覆盖：401（未登录）/ 403（无权限）/ 通配 "*" / 前缀 "xxx:*" / 精确匹配
 */
class PermissionAspectTest {

    private SysPermissionMapper permissionMapper;
    private JwtUtil jwtUtil;
    private PermissionAspect aspect;
    private ProceedingJoinPoint joinPoint;

    private static RequiresPermission annotation(String value) {
        return new RequiresPermission() {
            @Override
            public String value() {
                return value;
            }

            @Override
            public Class<? extends Annotation> annotationType() {
                return RequiresPermission.class;
            }
        };
    }

    @BeforeEach
    void setUp() {
        permissionMapper = mock(SysPermissionMapper.class);
        jwtUtil = mock(JwtUtil.class);
        aspect = new PermissionAspect(permissionMapper, jwtUtil);
        joinPoint = mock(ProceedingJoinPoint.class);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void setupRequest(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    @DisplayName("401：无 Authorization 头 / token 无效")
    void unauthorizedWhenNoValidToken() throws Throwable {
        setupRequest(null);
        when(jwtUtil.getUserId(any())).thenReturn(null);

        BizException e = assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotation("purchase:approve")));
        assertEquals(401, e.getCode());
        verify(joinPoint, never()).proceed();
    }

    @Test
    @DisplayName("403：已登录但无对应权限编码")
    void forbiddenWhenNoPermission() throws Throwable {
        setupRequest("Bearer valid-token");
        when(jwtUtil.getUserId("valid-token")).thenReturn(10L);
        when(permissionMapper.selectPermCodesByUserId(10L))
                .thenReturn(List.of("product:read"));

        BizException e = assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotation("purchase:approve")));
        assertEquals(403, e.getCode());
        assertTrue(e.getMessage().contains("purchase:approve"));
        verify(joinPoint, never()).proceed();
    }

    @Test
    @DisplayName("放行：精确匹配权限编码")
    void exactMatchPasses() throws Throwable {
        setupRequest("Bearer valid-token");
        when(jwtUtil.getUserId("valid-token")).thenReturn(10L);
        when(permissionMapper.selectPermCodesByUserId(10L))
                .thenReturn(List.of("purchase:approve"));

        assertDoesNotThrow(() -> aspect.around(joinPoint, annotation("purchase:approve")));
        verify(joinPoint).proceed();
    }

    @Test
    @DisplayName("放行：超级管理员通配 \"*\"")
    void wildcardPasses() throws Throwable {
        setupRequest("Bearer admin-token");
        when(jwtUtil.getUserId("admin-token")).thenReturn(1L);
        when(permissionMapper.selectPermCodesByUserId(1L)).thenReturn(List.of("*"));

        assertDoesNotThrow(() -> aspect.around(joinPoint, annotation("inventory:ship")));
        verify(joinPoint).proceed();
    }

    @Test
    @DisplayName("放行：前缀通配 \"purchase:*\" 覆盖 purchase:approve / purchase:create")
    void prefixWildcardPasses() throws Throwable {
        setupRequest("Bearer manager-token");
        when(jwtUtil.getUserId("manager-token")).thenReturn(20L);
        when(permissionMapper.selectPermCodesByUserId(20L))
                .thenReturn(List.of("purchase:*"));

        assertDoesNotThrow(() -> aspect.around(joinPoint, annotation("purchase:approve")));
        assertDoesNotThrow(() -> aspect.around(joinPoint, annotation("purchase:create")));
        verify(joinPoint, times(2)).proceed();
    }

    @Test
    @DisplayName("403：前缀通配不跨模块（\"purchase:*\" 不能覆盖 \"inventory:ship\"）")
    void prefixDoesNotCrossModule() throws Throwable {
        setupRequest("Bearer manager-token");
        when(jwtUtil.getUserId("manager-token")).thenReturn(20L);
        when(permissionMapper.selectPermCodesByUserId(20L))
                .thenReturn(List.of("purchase:*"));

        BizException e = assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotation("inventory:ship")));
        assertEquals(403, e.getCode());
    }

    @Test
    @DisplayName("403：权限列表为空拒绝一切")
    void emptyPermissionDenied() throws Throwable {
        setupRequest("Bearer valid-token");
        when(jwtUtil.getUserId("valid-token")).thenReturn(10L);
        when(permissionMapper.selectPermCodesByUserId(10L)).thenReturn(List.of());

        assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotation("purchase:approve")));
    }

    @Test
    @DisplayName("非 Web 上下文：抛出业务异常")
    void nonWebContextRejected() {
        RequestContextHolder.resetRequestAttributes();
        BizException e = assertThrows(BizException.class,
                () -> aspect.around(joinPoint, annotation("purchase:approve")));
        assertTrue(e.getMessage().contains("非 Web 请求上下文"));
    }
}
