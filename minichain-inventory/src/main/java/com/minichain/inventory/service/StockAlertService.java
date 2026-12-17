package com.minichain.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.inventory.entity.AlertRecord;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.mapper.AlertRecordMapper;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 库存预警服务：低库存 / 临期 / 呆滞 三类定时扫描
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockAlertService {

    private final InventoryMapper inventoryMapper;
    private final AlertRecordMapper alertRecordMapper;
    private final InventoryLogMapper inventoryLogMapper;

    /** 临期阈值（天数） */
    @Value("${minichain.alert.expiring-days:30}")
    private int expiringDays;

    /** 呆滞阈值（天数无出入库流水） */
    @Value("${minichain.alert.stagnant-days:90}")
    private int stagnantDays;

    /**
     * 三类预警扫描：每小时执行一次（写 AlertRecord 表，去重：同批次未处理记录不重复写）
     */
    @Scheduled(cron = "0 0 * * * ?")
    public void scan() {
        scanLowStock();
        scanExpiring();
        scanStagnant();
    }

    /** 低库存：qty < minQty */
    public void scanLowStock() {
        List<Inventory> lows = inventoryMapper.selectList(
                Wrappers.<Inventory>lambdaQuery()
                        .apply("qty < min_qty")
                        .gt(Inventory::getMinQty, 0));
        for (Inventory inv : lows) {
            saveAlert("LOW_STOCK", inv.getOrgId(), inv.getSkuId(), inv.getBatchNo(), inv.getLocationId(),
                    "低库存预警: 现存 " + inv.getQty() + " 低于阈值 " + inv.getMinQty());
        }
    }

    /** 临期：expiryDate 距今 < expiringDays 天 */
    public void scanExpiring() {
        LocalDate deadline = LocalDate.now().plusDays(expiringDays);
        List<Inventory> expiring = inventoryMapper.selectList(
                Wrappers.<Inventory>lambdaQuery()
                        .isNotNull(Inventory::getExpiryDate)
                        .lt(Inventory::getExpiryDate, deadline)
                        .ne(Inventory::getQty, 0));
        for (Inventory inv : expiring) {
            saveAlert("EXPIRING", inv.getOrgId(), inv.getSkuId(), inv.getBatchNo(), inv.getLocationId(),
                    "临期预警: 效期 " + inv.getExpiryDate() + "，距今不足 " + expiringDays + " 天");
        }
    }

    /** 呆滞：stagnantDays 天无出入库流水 */
    public void scanStagnant() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(stagnantDays);
        Map<String, LocalDateTime> lastMove = new java.util.HashMap<>();
        for (Map<String, Object> row : inventoryLogMapper.selectLastMoveTime()) {
            Object t = row.get("lastTime");
            if (t instanceof LocalDateTime dt) {
                lastMove.put(row.get("skuId") + ":" + row.get("batchNo"), dt);
            }
        }
        List<Inventory> all = inventoryMapper.selectList(
                Wrappers.<Inventory>lambdaQuery().ne(Inventory::getQty, 0));
        for (Inventory inv : all) {
            LocalDateTime last = lastMove.get(inv.getSkuId() + ":" + inv.getBatchNo());
            if (last == null || last.isBefore(threshold)) {
                saveAlert("STAGNANT", inv.getOrgId(), inv.getSkuId(), inv.getBatchNo(), inv.getLocationId(),
                        "呆滞预警: 超过 " + stagnantDays + " 天无出入库流水");
            }
        }
    }

    /** 写预警记录（同类型同批次未处理记录去重），orgId 随库存记录透传 */
    private void saveAlert(String type, Long orgId, Long skuId, String batchNo, Long locationId, String message) {
        long exists = alertRecordMapper.selectCount(Wrappers.<AlertRecord>lambdaQuery()
                .eq(AlertRecord::getAlertType, type)
                .eq(AlertRecord::getSkuId, skuId)
                .eq(batchNo != null, AlertRecord::getBatchNo, batchNo)
                .eq(AlertRecord::getHandled, 1)
                .ge(AlertRecord::getCreateTime, LocalDateTime.now().minusDays(1)));
        if (exists > 0) {
            return;
        }
        AlertRecord record = new AlertRecord();
        record.setOrgId(orgId);
        record.setAlertType(type);
        record.setSkuId(skuId);
        record.setBatchNo(batchNo);
        record.setLocationId(locationId);
        record.setMessage(message);
        record.setHandled(1); // 1-未处理
        alertRecordMapper.insert(record);
        log.info("库存预警: [{}] skuId={}, {}", type, skuId, message);
    }

    /**
     * 分页查询预警记录（按组织隔离）
     */
    public Page<AlertRecord> pageAlerts(long page, long size, String alertType, Long orgId) {
        return alertRecordMapper.selectPage(new Page<>(page, size),
                Wrappers.<AlertRecord>lambdaQuery()
                        .eq(alertType != null && !alertType.isBlank(), AlertRecord::getAlertType, alertType)
                        .eq(orgId != null, AlertRecord::getOrgId, orgId)
                        .orderByDesc(AlertRecord::getCreateTime));
    }

    /**
     * 分页查询预警富字段视图（join SKU/库位/仓库/库存，供前端预警页展示）
     */
    public Page<Map<String, Object>> pageAlertView(long page, long size, String alertType, Long orgId) {
        Page<Map<String, Object>> p = new Page<>(page, size);
        List<Map<String, Object>> records = alertRecordMapper.selectAlertView(p, orgId, alertType);
        return p.setRecords(records);
    }

    /**
     * 处理预警：未处理 -> 已处理（handled 1 -> 0），校验组织归属
     */
    public void handleAlert(Long id, Long orgId) {
        AlertRecord record = alertRecordMapper.selectById(id);
        if (record == null) {
            throw new com.minichain.common.BizException("预警记录不存在");
        }
        if (orgId != null && record.getOrgId() != null && !orgId.equals(record.getOrgId())) {
            throw new com.minichain.common.BizException(403, "无权处理其他组织的预警");
        }
        AlertRecord upd = new AlertRecord();
        upd.setId(id);
        upd.setHandled(0); // 0-已处理
        alertRecordMapper.updateById(upd);
    }
}
