package com.minichain.user.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.user.dto.LoginRequest;
import com.minichain.user.entity.SysUser;
import com.minichain.user.mapper.SysUserMapper;
import com.minichain.user.util.JwtUtil;
import com.minichain.user.util.PasswordUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 登录 / 当前用户信息
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class AuthController {

    private final SysUserMapper userMapper;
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
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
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
