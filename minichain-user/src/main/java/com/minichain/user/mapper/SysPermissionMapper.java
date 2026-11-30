package com.minichain.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.user.entity.SysPermission;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysPermissionMapper extends BaseMapper<SysPermission> {

    /**
     * 查询用户拥有的所有权限编码（用户 -> 角色 -> 权限）
     */
    @Select("""
            SELECT DISTINCT p.perm_code
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            JOIN sys_user_role ur ON ur.role_id = rp.role_id
            WHERE ur.user_id = #{userId}
            """)
    List<String> selectPermCodesByUserId(Long userId);
}
