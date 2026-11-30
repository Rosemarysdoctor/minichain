package com.minichain.inventory.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 出库单明细（拣货后记录批次/库位分配结果）
 */
@Data
@TableName("outbound_order_item")
public class OutboundOrderItem implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long orderId;

    private Long skuId;

    /** 应拣数量 */
    private Integer qty;

    /** 已拣数量 */
    private Integer pickedQty;

    /** 拣货批次号（FEFO 分配结果，跨批次时为主批次） */
    private String batchNo;

    /** 拣货库位（跨批次时为主批次库位） */
    private Long locationId;

    /** 批次效期（跨批次时为主批次效期） */
    private LocalDate expiryDate;

    /**
     * FEFO 完整分配明细 JSON（跨批次分配时记录全部批次），
     * 格式：[{"batchNo":"...","locationId":1,"expiryDate":"2026-01-01","qty":10}, ...]
     * 发货时按此明细逐批次扣减。
     */
    private String allocDetail;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
