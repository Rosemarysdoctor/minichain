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
 * 盘点单
 */
@Data
@TableName("stocktake_order")
public class StocktakeOrder implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    /** 盘点单号，唯一 */
    private String stocktakeNo;

    /** 盘点范围库区（可空 = 全仓盘点） */
    private String zone;

    /** WAIT_COUNT/COUNTING/WAIT_REVIEW/FINISHED */
    private String status;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
