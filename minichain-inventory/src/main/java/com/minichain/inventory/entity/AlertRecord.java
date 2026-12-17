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
 * 库存预警记录
 */
@Data
@TableName("alert_record")
public class AlertRecord implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属组织 ID（多租户隔离） */
    private Long orgId;

    /** 预警类型：LOW_STOCK-低库存 EXPIRING-临期 STAGNANT-呆滞 */
    private String alertType;

    private Long skuId;

    private String batchNo;

    private Long locationId;

    private String message;

    /** 1-未处理 0-已处理 */
    private Integer handled;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
