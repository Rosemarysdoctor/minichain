package com.minichain.user.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.Result;
import com.minichain.user.entity.SysRole;
import com.minichain.user.entity.SysRolePermission;
import com.minichain.user.mapper.SysRoleMapper;
import com.minichain.user.mapper.SysRolePermissionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色管理 + 角色权限绑定
 */
@RestController
@RequestMapping("/role")
@RequiredArgsConstructor
public class RoleController {

    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;

    @GetMapping("/list")
    public Result<List<SysRole>> list() {
        return Result.ok(roleMapper.selectList(Wrappers.emptyWrapper()));
    }

    @PostMapping
    public Result<Void> save(@RequestBody SysRole role) {
        roleMapper.insert(role);
        return Result.ok();
    }

    @PostMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody SysRole role) {
        role.setId(id);
        roleMapper.updateById(role);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        roleMapper.deleteById(id);
        return Result.ok();
    }

    /**
     * 角色权限绑定（全量覆盖）
     */
    @PostMapping("/{id}/permissions")
    @Transactional
    public Result<Void> bindPermissions(@PathVariable Long id, @RequestBody List<Long> permIds) {
        rolePermissionMapper.delete(Wrappers.<SysRolePermission>lambdaQuery()
                .eq(SysRolePermission::getRoleId, id));
        for (Long permId : permIds) {
            SysRolePermission rp = new SysRolePermission();
            rp.setRoleId(id);
            rp.setPermissionId(permId);
            rolePermissionMapper.insert(rp);
        }
        return Result.ok();
    }
}
