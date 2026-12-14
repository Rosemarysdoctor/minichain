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
 * 报损单
 */
@Data
@TableName("loss_report")
public class LossReport implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    /** 报损单号，唯一 */
    private String lossNo;

    private Long skuId;

    private String batchNo;

    private Long locationId;

    /** DAMAGED-破损 EXPIRED-过期 SHORTAGE-短缺 */
    private String lossType;

    private Integer qty;

    private String reason;

    /** PENDING_APPROVAL/APPROVED/PROCESSED */
    private String status;

    private String approver;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
