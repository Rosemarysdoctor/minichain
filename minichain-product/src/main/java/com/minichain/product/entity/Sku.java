package com.minichain.product.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * SKU（最小库存单位）
 */
@Data
@TableName("sku")
public class Sku implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离，空=平台共享） */
    private Long orgId;

    /** SKU 编码，唯一 */
    private String skuCode;

    /** 主条码（一品多码另存 sku_barcode 表） */
    private String barcode;

    private String name;

    private Long categoryId;

    /** 单位：件/盒/箱 */
    private String unit;

    /** 规格：如 500ml*24 */
    private String spec;

    private String brand;

    /** 是否需要批次/效期管理 */
    private Boolean batchRequired;

    /** 保质期天数（可空，空表示无效期管理） */
    private Integer shelfLifeDays;

    /** 1-上架 0-下架 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
