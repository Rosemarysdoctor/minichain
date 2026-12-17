package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.Warehouse;
import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import com.minichain.inventory.mapper.WarehouseMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 仓库管理：仓库 CRUD + 库位管理，按当前用户 org 隔离
 */
@RestController
@RequestMapping("/warehouse")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseMapper warehouseMapper;
    private final WarehouseLocationMapper locationMapper;
    private final InventoryMapper inventoryMapper;

    /**
     * 仓库列表（按当前用户 org 隔离；超管看全部）
     */
    @GetMapping("/list")
    public Result<List<Warehouse>> list(HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId == null) {
            return Result.ok(warehouseMapper.selectList(null));
        }
        return Result.ok(warehouseMapper.selectList(
                Wrappers.<Warehouse>lambdaQuery().eq(Warehouse::getOrgId, orgId)));
    }

    /**
     * 新建仓库（归属当前用户 org）
     */
    @PostMapping("/create")
    public Result<Warehouse> create(@RequestBody Warehouse warehouse, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId == null) {
            throw new BizException("平台超管请先指定所属组织");
        }
        if (warehouse.getWhName() == null || warehouse.getWhName().isBlank()) {
            throw new BizException("仓库名称不能为空");
        }
        warehouse.setId(null);
        warehouse.setOrgId(orgId);
        if (warehouse.getWhCode() == null || warehouse.getWhCode().isBlank()) {
            warehouse.setWhCode("WH-" + System.currentTimeMillis());
        }
        if (warehouse.getStatus() == null) {
            warehouse.setStatus(1);
        }
        warehouseMapper.insert(warehouse);
        return Result.ok(warehouse);
    }

    /**
     * 修改仓库
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Warehouse warehouse,
                               HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Warehouse exist = warehouseMapper.selectById(id);
        if (exist == null) {
            throw new BizException("仓库不存在");
        }
        if (orgId != null && !orgId.equals(exist.getOrgId())) {
            throw new BizException("无权操作其他组织的仓库");
        }
        warehouse.setId(id);
        warehouseMapper.updateById(warehouse);
        return Result.ok();
    }

    /**
     * 删除仓库（仅当仓库下无库位）
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Warehouse exist = warehouseMapper.selectById(id);
        if (exist == null) {
            throw new BizException("仓库不存在");
        }
        if (orgId != null && !orgId.equals(exist.getOrgId())) {
            throw new BizException("无权操作其他组织的仓库");
        }
        Long locCount = locationMapper.selectCount(
                Wrappers.<WarehouseLocation>lambdaQuery().eq(WarehouseLocation::getWarehouseId, id));
        if (locCount != null && locCount > 0) {
            throw new BizException("仓库下仍有库位，请先清理库位");
        }
        warehouseMapper.deleteById(id);
        return Result.ok();
    }

    /**
     * 库位列表（按仓库）
     */
    @GetMapping("/{id}/locations")
    public Result<List<WarehouseLocation>> locations(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Warehouse exist = warehouseMapper.selectById(id);
        if (exist == null) {
            throw new BizException("仓库不存在");
        }
        if (orgId != null && !orgId.equals(exist.getOrgId())) {
            throw new BizException("无权查看其他组织的仓库");
        }
        return Result.ok(locationMapper.selectList(
                Wrappers.<WarehouseLocation>lambdaQuery()
                        .eq(WarehouseLocation::getWarehouseId, id)
                        .orderByAsc(WarehouseLocation::getLocationCode)));
    }

    /**
     * 新建库位
     */
    @PostMapping("/{id}/locations")
    public Result<WarehouseLocation> createLocation(@PathVariable Long id,
                                                    @RequestBody WarehouseLocation location,
                                                    HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Warehouse exist = warehouseMapper.selectById(id);
        if (exist == null) {
            throw new BizException("仓库不存在");
        }
        if (orgId != null && !orgId.equals(exist.getOrgId())) {
            throw new BizException("无权操作其他组织的仓库");
        }
        if (location.getLocationCode() == null || location.getLocationCode().isBlank()) {
            throw new BizException("库位编码不能为空");
        }
        // 同一仓库下库位编码唯一
        Long dup = locationMapper.selectCount(Wrappers.<WarehouseLocation>lambdaQuery()
                .eq(WarehouseLocation::getWarehouseId, id)
                .eq(WarehouseLocation::getLocationCode, location.getLocationCode()));
        if (dup != null && dup > 0) {
            throw new BizException("库位编码已存在: " + location.getLocationCode());
        }
        location.setId(null);
        location.setWarehouseId(id);
        location.setOrgId(exist.getOrgId());
        if (location.getStatus() == null) {
            location.setStatus(1);
        }
        locationMapper.insert(location);
        return Result.ok(location);
    }

    /**
     * 删除库位（仅当库位下无库存记录）
     */
    @DeleteMapping("/locations/{locId}")
    public Result<Void> deleteLocation(@PathVariable Long locId, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        WarehouseLocation loc = locationMapper.selectById(locId);
        if (loc == null) {
            throw new BizException("库位不存在");
        }
        Warehouse wh = warehouseMapper.selectById(loc.getWarehouseId());
        if (wh == null) {
            throw new BizException("库位所属仓库不存在");
        }
        if (orgId != null && !orgId.equals(wh.getOrgId())) {
            throw new BizException("无权操作其他组织的库位");
        }
        Long invCount = inventoryMapper.selectCount(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getLocationId, locId));
        if (invCount != null && invCount > 0) {
            throw new BizException("库位下仍有库存，请先清空该库位");
        }
        locationMapper.deleteById(locId);
        return Result.ok();
    }

    /**
     * 停用 / 启用库位（status: 1-启用 0-停用）
     */
    @PutMapping("/locations/{locId}/status")
    public Result<Void> toggleLocation(@PathVariable Long locId,
                                       @RequestParam Integer status,
                                       HttpServletRequest request) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态参数非法，仅支持 0-停用 / 1-启用");
        }
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        WarehouseLocation loc = locationMapper.selectById(locId);
        if (loc == null) {
            throw new BizException("库位不存在");
        }
        Warehouse wh = warehouseMapper.selectById(loc.getWarehouseId());
        if (wh == null) {
            throw new BizException("库位所属仓库不存在");
        }
        if (orgId != null && !orgId.equals(wh.getOrgId())) {
            throw new BizException("无权操作其他组织的库位");
        }
        WarehouseLocation upd = new WarehouseLocation();
        upd.setId(locId);
        upd.setStatus(status);
        locationMapper.updateById(upd);
        return Result.ok();
    }
}
