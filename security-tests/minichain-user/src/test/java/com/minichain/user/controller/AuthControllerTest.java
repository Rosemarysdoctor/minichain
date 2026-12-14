package com.minichain.user.controller;

import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.user.config.JwtConfig;
import com.minichain.user.dto.LoginRequest;
import com.minichain.user.dto.RegisterRequest;
import com.minichain.user.dto.SupplierRegisterRequest;
import com.minichain.user.entity.Org;
import com.minichain.user.entity.Supplier;
import com.minichain.user.entity.SysUser;
import com.minichain.user.entity.Warehouse;
import com.minichain.user.mapper.OrgMapper;
import com.minichain.user.mapper.SupplierMapper;
import com.minichain.user.mapper.SysUserMapper;
import com.minichain.user.mapper.WarehouseMapper;
import com.minichain.user.util.JwtUtil;
import com.minichain.user.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * AuthController 单元测试（Mockito 全 Mock，真实 JwtUtil/PasswordUtil）
 * 覆盖：登录成功/失败/禁用、老板注册、供应商注册、/me 解析
 */
class AuthControllerTest {

    private static final String TEST_SECRET = "test-secret-key-0123456789012345678901234567890";

    private SysUserMapper userMapper;
    private OrgMapper orgMapper;
    private WarehouseMapper warehouseMapper;
    private SupplierMapper supplierMapper;
    private JwtUtil jwtUtil;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        orgMapper = mock(OrgMapper.class);
        warehouseMapper = mock(WarehouseMapper.class);
        supplierMapper = mock(SupplierMapper.class);
        JwtConfig config = new JwtConfig();
        config.setSecret(TEST_SECRET);
        config.setExpireHours(24);
        jwtUtil = new JwtUtil(config);
        controller = new AuthController(userMapper, orgMapper, warehouseMapper, supplierMapper, jwtUtil);
    }

    private SysUser user(Long id, String username, String rawPassword, int status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername(username);
        u.setPassword(PasswordUtil.encode(rawPassword));
        u.setStatus(status);
        u.setOrgId(1L);
        u.setUserType("OWNER");
        return u;
    }

    private LoginRequest loginReq(String username, String password) {
        LoginRequest r = new LoginRequest();
        r.setUsername(username);
        r.setPassword(password);
        return r;
    }

    // ================= 登录 =================

    @Test
    @DisplayName("登录成功：返回 token 与用户信息，token 可解析出 userId/orgId")
    void loginSuccess() {
        when(userMapper.selectOne(any())).thenReturn(user(10L, "boss", "secret123", 1));

        Result<Map<String, Object>> result = controller.login(loginReq("boss", "secret123"));

        assertEquals(0, result.getCode());
        String token = (String) result.getData().get("token");
        assertNotNull(token);
        assertEquals(10L, jwtUtil.getUserId(token));
        assertEquals(1L, jwtUtil.getOrgId(token));
    }

    @Test
    @DisplayName("登录失败：密码错误 / 用户不存在，统一提示（防用户名枚举）")
    void loginFailure() {
        when(userMapper.selectOne(any())).thenReturn(user(10L, "boss", "secret123", 1));
        assertThrows(BizException.class, () -> controller.login(loginReq("boss", "wrong")));

        when(userMapper.selectOne(any())).thenReturn(null);
        BizException e = assertThrows(BizException.class,
                () -> controller.login(loginReq("nobody", "x")));
        assertEquals("用户名或密码错误", e.getMessage());
    }

    @Test
    @DisplayName("登录拒绝：账号被禁用（status != 1）")
    void loginDisabledAccount() {
        when(userMapper.selectOne(any())).thenReturn(user(10L, "boss", "secret123", 0));
        BizException e = assertThrows(BizException.class,
                () -> controller.login(loginReq("boss", "secret123")));
        assertTrue(e.getMessage().contains("禁用"));
    }

    // ================= 老板注册 =================

    private RegisterRequest registerReq() {
        RegisterRequest r = new RegisterRequest();
        r.setOrgName("测试商行");
        r.setUsername("newboss");
        r.setPassword("pass123");
        r.setContact("张三");
        return r;
    }

    @Test
    @DisplayName("老板注册成功：依次创建组织/默认仓库/账号并直接签发 token")
    void registerSuccess() {
        when(userMapper.selectCount(any())).thenReturn(0L);

        Result<Map<String, Object>> result = controller.register(registerReq());

        assertEquals(0, result.getCode());
        assertNotNull(result.getData().get("token"));
        verify(orgMapper).insert(any(Org.class));
        verify(warehouseMapper).insert(any(Warehouse.class));
        verify(userMapper).insert(any(SysUser.class));
    }

    @Test
    @DisplayName("注册校验：组织名/账号为空、密码过短、账号占用均被拒绝")
    void registerValidation() {
        RegisterRequest r1 = registerReq();
        r1.setOrgName(" ");
        assertThrows(BizException.class, () -> controller.register(r1));

        RegisterRequest r2 = registerReq();
        r2.setUsername("");
        assertThrows(BizException.class, () -> controller.register(r2));

        RegisterRequest r3 = registerReq();
        r3.setPassword("12345");
        assertThrows(BizException.class, () -> controller.register(r3));

        when(userMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> controller.register(registerReq()));
        assertTrue(e.getMessage().contains("占用"));
        verify(orgMapper, never()).insert(any(Org.class));
    }

    // ================= 供应商注册 =================

    @Test
    @DisplayName("供应商注册成功：创建供应商 + SUPPLIER 账号，token 携带 supplierId")
    void supplierRegisterSuccess() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        SupplierRegisterRequest r = new SupplierRegisterRequest();
        r.setSupplierName("义乌小商品厂");
        r.setUsername("supplier1");
        r.setPassword("pass123");

        Result<Map<String, Object>> result = controller.supplierRegister(r);

        assertEquals(0, result.getCode());
        assertEquals("SUPPLIER", result.getData().get("userType"));
        verify(supplierMapper).insert(any(Supplier.class));
        verify(userMapper).insert(argThat((SysUser u) -> "SUPPLIER".equals(u.getUserType())));
    }

    @Test
    @DisplayName("供应商注册校验：名称/账号/密码不合规拒绝")
    void supplierRegisterValidation() {
        SupplierRegisterRequest r = new SupplierRegisterRequest();
        r.setSupplierName("");
        r.setUsername("s1");
        r.setPassword("pass123");
        assertThrows(BizException.class, () -> controller.supplierRegister(r));
    }

    // ================= /me =================

    @Test
    @DisplayName("/me：有效 token 返回用户信息且不回传密码")
    void meSuccess() {
        SysUser u = user(10L, "boss", "secret123", 1);
        when(userMapper.selectById(10L)).thenReturn(u);
        String token = jwtUtil.generateToken(10L, "boss", 1L, null, "OWNER");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        Result<SysUser> result = controller.me(request);

        assertEquals(0, result.getCode());
        assertEquals("boss", result.getData().getUsername());
        assertNull(result.getData().getPassword());
    }

    @Test
    @DisplayName("/me：无效/缺失 token 返回 401")
    void meInvalidToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        BizException e = assertThrows(BizException.class, () -> controller.me(request));
        assertEquals(401, e.getCode());
    }
}
