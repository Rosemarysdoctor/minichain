package com.minichain.product.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 供应商-SKU 关联（供货价）
 */
@Data
@TableName("supplier_sku")
public class SupplierSku implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long supplierId;

    private Long skuId;

    /** 供货价 */
    private BigDecimal supplyPrice;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
