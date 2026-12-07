package com.minichain.purchase.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 组织(老板) ↔ 供应商 供货关系（多对多）
 */
@Data
@TableName("org_supplier")
public class OrgSupplier implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long orgId;

    private Long supplierId;

    /** 1-合作中 0-已解除 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
