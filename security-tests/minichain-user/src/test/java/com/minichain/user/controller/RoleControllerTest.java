package com.minichain.user.controller;

import com.minichain.common.Result;
import com.minichain.user.entity.SysRole;
import com.minichain.user.entity.SysRolePermission;
import com.minichain.user.mapper.SysRoleMapper;
import com.minichain.user.mapper.SysRolePermissionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RoleController 单元测试：角色 CRUD + 权限绑定
 */
class RoleControllerTest {

    private SysRoleMapper roleMapper;
    private SysRolePermissionMapper rolePermissionMapper;
    private RoleController controller;

    @BeforeEach
    void setUp() {
        roleMapper = mock(SysRoleMapper.class);
        rolePermissionMapper = mock(SysRolePermissionMapper.class);
        controller = new RoleController(roleMapper, rolePermissionMapper);
    }

    @Test
    @DisplayName("角色列表：返回全部角色")
    void listRoles() {
        SysRole r = new SysRole();
        r.setId(1L);
        when(roleMapper.selectList(any())).thenReturn(List.of(r));

        Result<List<SysRole>> result = controller.list();

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
    }

    @Test
    @DisplayName("新增/更新/删除角色")
    void crudRole() {
        SysRole r = new SysRole();
        controller.save(r);
        verify(roleMapper).insert(any(SysRole.class));

        controller.update(3L, r);
        ArgumentCaptor<SysRole> captor = ArgumentCaptor.forClass(SysRole.class);
        verify(roleMapper).updateById(captor.capture());
        assertEquals(3L, captor.getValue().getId());

        controller.delete(3L);
        verify(roleMapper).deleteById(3L);
    }

    @Test
    @DisplayName("权限绑定：先清空旧权限再全量插入")
    void bindPermissions() {
        controller.bindPermissions(2L, List.of(10L, 11L, 12L));

        verify(rolePermissionMapper).delete(any());
        ArgumentCaptor<SysRolePermission> captor = ArgumentCaptor.forClass(SysRolePermission.class);
        verify(rolePermissionMapper, times(3)).insert(captor.capture());
        assertEquals(2L, captor.getAllValues().get(0).getRoleId());
        assertEquals(12L, captor.getAllValues().get(2).getPermissionId());
    }
}
