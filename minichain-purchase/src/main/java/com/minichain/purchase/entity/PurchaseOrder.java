package com.minichain.purchase.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 采购单
 */
@Data
@TableName("purchase_order")
public class PurchaseOrder implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    /** 单号，唯一 */
    private String orderNo;

    private Long supplierId;

    /** 提交人（用户 ID），职责分离校验用 */
    private Long creatorId;

    /** 审批人（用户 ID），审批通过时记录 */
    private Long approverId;

    /** 状态：DRAFT/PENDING_APPROVAL/APPROVED/ORDERED/PARTIAL_ARRIVED/COMPLETED/CANCELLED */
    private String status;

    /** 跟单员 */
    private String companion;

    private BigDecimal totalAmount;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 采购单明细（非表字段，查询时手动填充，供供应商入库申请自动带出） */
    @TableField(exist = false)
    private List<Map<String, Object>> items;
}
