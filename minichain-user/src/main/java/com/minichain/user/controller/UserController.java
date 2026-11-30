package com.minichain.user.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.user.entity.SysUser;
import com.minichain.user.entity.SysUserRole;
import com.minichain.user.mapper.SysUserMapper;
import com.minichain.user.mapper.SysUserRoleMapper;
import com.minichain.user.util.PasswordUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户管理 CRUD + 用户角色绑定
 */
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    @GetMapping("/page")
    public Result<PageResult<SysUser>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size,
                                            @RequestParam(required = false) String username) {
        Page<SysUser> p = userMapper.selectPage(new Page<>(page, size),
                Wrappers.<SysUser>lambdaQuery()
                        .like(username != null && !username.isBlank(), SysUser::getUsername, username));
        p.getRecords().forEach(u -> u.setPassword(null));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @PostMapping
    public Result<Void> save(@RequestBody SysUser user) {
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new com.minichain.common.BizException("密码不能为空");
        }
        // 密码 BCrypt 加密后落库，数据库不存明文
        user.setPassword(PasswordUtil.encode(user.getPassword()));
        userMapper.insert(user);
        return Result.ok();
    }

    @PostMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysUser user) {
        user.setId(id);
        // 更新时不回传密码字段，避免覆盖为 null 或误改；密码修改走独立接口
        user.setPassword(null);
        userMapper.updateById(user);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userMapper.deleteById(id);
        return Result.ok();
    }

    /**
     * 用户角色绑定（全量覆盖）
     */
    @PostMapping("/{id}/roles")
    @Transactional
    public Result<Void> bindRoles(@PathVariable Long id, @RequestBody List<Long> roleIds) {
        userRoleMapper.delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, id));
        for (Long roleId : roleIds) {
            SysUserRole ur = new SysUserRole();
            ur.setUserId(id);
            ur.setRoleId(roleId);
            userRoleMapper.insert(ur);
        }
        return Result.ok();
    }
}
