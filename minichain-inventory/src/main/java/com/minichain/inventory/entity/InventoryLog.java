package com.minichain.inventory.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 库存流水（所有库存变动的审计日志，也是呆滞预警与报表的数据源）
 */
@Data
@TableName("inventory_log")
public class InventoryLog implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    private Long skuId;

    private String batchNo;

    private Long locationId;

    /** 操作类型：IN-入库 OUT-出库 LOCK-锁定 ADJUST-盘点调整 LOSS-报损 */
    private String opType;

    /** 变动数量 */
    private Integer qty;

    /** 关联单号 */
    private String bizNo;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
