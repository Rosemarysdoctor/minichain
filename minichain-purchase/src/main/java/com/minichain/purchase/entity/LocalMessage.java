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
 * 本地消息表（防丢单核心设计）
 * <p>
 * 与业务变更同事务写入 INIT 消息 -> 异步发送 MQ -> 消费方确认后置 CONFIRMED；
 * 定时任务扫描 INIT 消息重发，超过 5 次置 FAILED 告警。
 */
@Data
@TableName("local_message")
public class LocalMessage implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 消息唯一 ID（消费幂等键） */
    private String messageId;

    /** 业务类型：PURCHASE_CREATED / PURCHASE_ORDERED */
    private String bizType;

    /** 业务单据 ID */
    private Long bizId;

    /** 消息体 JSON 字符串 */
    private String payload;

    /** INIT / CONFIRMED / FAILED */
    private String status;

    /** 重试次数 */
    private Integer retryCount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
