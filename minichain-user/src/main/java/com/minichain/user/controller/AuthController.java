package com.minichain.user.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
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
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 登录 / 当前用户信息 / 老板自助注册
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class AuthController {

    private final SysUserMapper userMapper;
    private final OrgMapper orgMapper;
    private final WarehouseMapper warehouseMapper;
    private final SupplierMapper supplierMapper;
    private final JwtUtil jwtUtil;

    /**
     * 账号密码登录
     * <p>
     * 密码使用 BCrypt 加密存储与比对（PasswordUtil）；
     * TODO 生产环境：登录接口应加图形验证码与防暴力破解限流。
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginRequest req) {
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.getUsername()));
        if (user == null || !PasswordUtil.matches(req.getPassword(), user.getPassword())) {
            throw new BizException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException("账号已禁用");
        }
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getOrgId(),
                user.getSupplierId(), user.getUserType());

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        data.put("orgId", user.getOrgId());
        data.put("userType", user.getUserType());
        data.put("supplierId", user.getSupplierId());
        return Result.ok(data);
    }

    /**
     * 老板自助注册：创建组织 + 老板账号 + 默认仓库
     */
    @PostMapping("/register")
    @Transactional
    public Result<Map<String, Object>> register(@RequestBody RegisterRequest req) {
        if (req.getOrgName() == null || req.getOrgName().isBlank()) {
            throw new BizException("组织名称不能为空");
        }
        if (req.getUsername() == null || req.getUsername().isBlank()) {
            throw new BizException("登录账号不能为空");
        }
        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        // 账号唯一性校验
        Long exists = userMapper.selectCount(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException("该登录账号已被占用");
        }

        // 1. 创建组织
        Org org = new Org();
        org.setOrgName(req.getOrgName());
        org.setContact(req.getContact());
        org.setPhone(req.getPhone());
        org.setStatus(1);
        orgMapper.insert(org);

        // 2. 创建默认仓库
        Warehouse wh = new Warehouse();
        wh.setOrgId(org.getId());
        wh.setWhName(req.getWarehouseName() == null || req.getWarehouseName().isBlank()
                ? "默认仓库" : req.getWarehouseName());
        wh.setWhCode("WH-" + org.getId());
        wh.setStatus(1);
        warehouseMapper.insert(wh);

        // 3. 创建老板账号（org_id 指向新组织）
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPassword(PasswordUtil.encode(req.getPassword()));
        user.setNickname(req.getContact() != null ? req.getContact() : req.getUsername());
        user.setOrgId(org.getId());
        user.setStatus(1);
        userMapper.insert(user);

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), org.getId());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("orgId", org.getId());
        data.put("orgName", org.getOrgName());
        data.put("warehouseId", wh.getId());
        return Result.ok(data);
    }

    /**
     * 供应商自助注册：创建供应商主数据 + 供应商登录账号
     */
    @PostMapping("/supplier/register")
    @Transactional
    public Result<Map<String, Object>> supplierRegister(@RequestBody SupplierRegisterRequest req) {
        if (req.getSupplierName() == null || req.getSupplierName().isBlank()) {
            throw new BizException("供应商名称不能为空");
        }
        if (req.getUsername() == null || req.getUsername().isBlank()) {
            throw new BizException("登录账号不能为空");
        }
        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        Long exists = userMapper.selectCount(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException("该登录账号已被占用");
        }

        // 1. 创建供应商主数据
        Supplier supplier = new Supplier();
        supplier.setSupplierName(req.getSupplierName());
        supplier.setContact(req.getContact());
        supplier.setPhone(req.getPhone());
        supplier.setAddress(req.getAddress());
        supplier.setStatus(1);
        supplierMapper.insert(supplier);

        // 2. 创建供应商账号（user_type = SUPPLIER，supplier_id 指向供应商）
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPassword(PasswordUtil.encode(req.getPassword()));
        user.setNickname(req.getContact() != null ? req.getContact() : req.getSupplierName());
        user.setUserType("SUPPLIER");
        user.setSupplierId(supplier.getId());
        user.setStatus(1);
        userMapper.insert(user);

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), null, supplier.getId(), "SUPPLIER");
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("userType", "SUPPLIER");
        data.put("supplierId", supplier.getId());
        data.put("supplierName", supplier.getSupplierName());
        return Result.ok(data);
    }

    /**
     * 从 token 解析当前登录用户信息
     */
    @GetMapping("/me")
    public Result<SysUser> me(HttpServletRequest request) {
        String token = request.getHeader("Authorization");
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        Claims claims = jwtUtil.parseToken(token);
        if (claims == null) {
            throw new BizException(401, "token 无效或已过期");
        }
        SysUser user = userMapper.selectById(Long.valueOf(claims.get("userId").toString()));
        if (user != null) {
            user.setPassword(null); // 不回传密码
        }
        return Result.ok(user);
    }
}
