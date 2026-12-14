package com.minichain.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.LossReport;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.LossReportMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 报损服务：报损登记 -> 审批 -> 处理核销库存
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LossReportService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final LossReportMapper lossReportMapper;
    private final InventoryMapper inventoryMapper;
    private final InboundService inboundService;
    private final com.minichain.inventory.util.DistributedLockUtil lockUtil;

    /**
     * 报损登记（PENDING_APPROVAL）
     */
    @Transactional
    public LossReport create(LossReport report) {
        report.setLossNo("LR" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100, 999));
        report.setStatus(StateMachines.LossStatus.PENDING_APPROVAL.name());
        lossReportMapper.insert(report);
        return report;
    }

    /**
     * 审批：PENDING_APPROVAL -> APPROVED
     */
    @Transactional
    public void approve(Long id, String approver) {
        LossReport report = mustGet(id);
        StateMachines.LossStatus status = StateMachines.LossStatus.valueOf(report.getStatus());
        if (status != StateMachines.LossStatus.PENDING_APPROVAL) {
            throw new BizException("非法状态流转: " + status + " -> APPROVED");
        }
        report.setStatus(StateMachines.LossStatus.APPROVED.name());
        report.setApprover(approver);
        lossReportMapper.updateById(report);
    }

    /**
     * 处理（核销库存）：APPROVED -> PROCESSED
     * 扣减对应批次库存并写报损流水。
     */
    @Transactional
    public void process(Long id, Long orgId) {
        LossReport report = mustGet(id);
        StateMachines.LossStatus status = StateMachines.LossStatus.valueOf(report.getStatus());
        if (status != StateMachines.LossStatus.APPROVED) {
            throw new BizException("非法状态流转: " + status + " -> PROCESSED");
        }

        // 分布式锁保护库存扣减
        String lockKey = "loss:sku:" + report.getSkuId();
        String token = lockUtil.lock(lockKey, Duration.ofSeconds(10), Duration.ofSeconds(5));
        if (token == null) {
            throw new BizException("获取库存锁失败，请稍后重试");
        }
        try {
            Inventory inv = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                    .eq(Inventory::getSkuId, report.getSkuId())
                    .eq(Inventory::getBatchNo, report.getBatchNo())
                    .eq(orgId != null, Inventory::getOrgId, orgId)
                    .eq(report.getLocationId() != null, Inventory::getLocationId, report.getLocationId()));
            if (inv == null || inv.getQty() < report.getQty()) {
                throw new BizException("报损核销异常：批次库存不足");
            }
            inv.setQty(inv.getQty() - report.getQty());
            inventoryMapper.updateById(inv);

            inboundService.writeLog(report.getSkuId(), report.getBatchNo(), report.getLocationId(),
                    "LOSS", report.getQty(), report.getLossNo(), "报损核销: " + report.getReason(), orgId);
        } finally {
            lockUtil.unlock(lockKey, token);
        }

        report.setStatus(StateMachines.LossStatus.PROCESSED.name());
        lossReportMapper.updateById(report);
    }

    private LossReport mustGet(Long id) {
        LossReport report = lossReportMapper.selectById(id);
        if (report == null) {
            throw new BizException("报损单不存在: " + id);
        }
        return report;
    }
}
