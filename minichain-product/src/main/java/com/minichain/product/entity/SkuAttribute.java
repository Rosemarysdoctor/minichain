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
 * SKU 扩展属性（颜色/尺寸等键值对）
 */
@Data
@TableName("sku_attribute")
public class SkuAttribute implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long skuId;

    private String attrName;

    private String attrValue;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
