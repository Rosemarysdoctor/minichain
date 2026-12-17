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
 * 仓库库位（区/巷道/货架/位 四级定位）
 */
@Data
@TableName("warehouse_location")
public class WarehouseLocation implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属仓库 ID */
    private Long warehouseId;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    /** 库位编码，唯一 */
    private String locationCode;

    /** 存储区（按品类分区，如 SNACK/DAILY/STATIONERY） */
    private String zone;

    private String aisle;

    private String shelf;

    private String position;

    /** 库位容量（可存放件数） */
    private Integer capacity;

    /** 热度分（越高越靠近拣货区，出库效率越高） */
    private Integer heatScore;

    /** 1-可用 0-停用 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
