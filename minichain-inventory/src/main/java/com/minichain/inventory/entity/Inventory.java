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
 * 库存（SKU + 批次 + 库位 三维粒度）
 */
@Data
@TableName("inventory")
public class Inventory implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    private Long skuId;

    /** 批次号 */
    private String batchNo;

    /** 效期（批次必需，可空 = 无效期管理 SKU） */
    private LocalDate expiryDate;

    /** 库位 ID */
    private Long locationId;

    /** 现存量 */
    private Integer qty;

    /** 锁定量（拣货锁定） */
    private Integer lockedQty;

    /** 最低库存（低库存预警阈值） */
    private Integer minQty;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
