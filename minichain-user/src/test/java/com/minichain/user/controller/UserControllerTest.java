package com.minichain.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.user.entity.SysUser;
import com.minichain.user.entity.SysUserRole;
import com.minichain.user.mapper.SysUserMapper;
import com.minichain.user.mapper.SysUserRoleMapper;
import com.minichain.user.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * UserController 单元测试：用户 CRUD + 角色绑定
 */
class UserControllerTest {

    private SysUserMapper userMapper;
    private SysUserRoleMapper userRoleMapper;
    private UserController controller;

    @BeforeEach
    void setUp() {
        userMapper = mock(SysUserMapper.class);
        userRoleMapper = mock(SysUserRoleMapper.class);
        controller = new UserController(userMapper, userRoleMapper);
    }

    @Test
    @DisplayName("分页查询：返回数据且密码字段置空")
    @SuppressWarnings("unchecked")
    void pageMasksPassword() {
        SysUser u = new SysUser();
        u.setId(1L);
        u.setUsername("boss");
        u.setPassword("hashed");
        Page<SysUser> page = new Page<>(1, 10);
        page.setRecords(List.of(u));
        page.setTotal(1);
        when(userMapper.selectPage(any(Page.class), any())).thenReturn(page);

        Result<PageResult<SysUser>> result = controller.page(1, 10, null);

        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().getTotal());
        assertNull(result.getData().getRecords().get(0).getPassword());
    }

    @Test
    @DisplayName("新增用户：密码必须非空且落库前 BCrypt 加密")
    void saveEncryptsPassword() {
        SysUser u = new SysUser();
        u.setUsername("staff1");
        u.setPassword("plain123");

        Result<Void> result = controller.save(u);

        assertEquals(0, result.getCode());
        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insert(captor.capture());
        String stored = captor.getValue().getPassword();
        assertNotEquals("plain123", stored);
        assertTrue(PasswordUtil.matches("plain123", stored));
    }

    @Test
    @DisplayName("新增用户：密码为空拒绝")
    void saveRejectsBlankPassword() {
        SysUser u = new SysUser();
        u.setPassword("  ");
        assertThrows(BizException.class, () -> controller.save(u));
        verify(userMapper, never()).insert(any(SysUser.class));
    }

    @Test
    @DisplayName("更新用户：密码字段强制置空，防止被误覆盖")
    void updateClearsPassword() {
        SysUser u = new SysUser();
        u.setPassword("should-be-cleared");

        controller.update(5L, u);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).updateById(captor.capture());
        assertEquals(5L, captor.getValue().getId());
        assertNull(captor.getValue().getPassword());
    }

    @Test
    @DisplayName("删除用户：按 id 删除")
    void deleteUser() {
        controller.delete(5L);
        verify(userMapper).deleteById(5L);
    }

    @Test
    @DisplayName("角色绑定：先清空旧绑定再全量插入新角色")
    void bindRoles() {
        controller.bindRoles(7L, List.of(1L, 2L));

        verify(userRoleMapper).delete(any());
        ArgumentCaptor<SysUserRole> captor = ArgumentCaptor.forClass(SysUserRole.class);
        verify(userRoleMapper, times(2)).insert(captor.capture());
        List<SysUserRole> inserted = captor.getAllValues();
        assertEquals(7L, inserted.get(0).getUserId());
        assertEquals(1L, inserted.get(0).getRoleId());
        assertEquals(2L, inserted.get(1).getRoleId());
    }
}
