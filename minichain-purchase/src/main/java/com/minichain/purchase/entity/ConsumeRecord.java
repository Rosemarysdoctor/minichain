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
 * 消费幂等记录表（消息防重）
 * <p>
 * 以 message_id 建唯一索引，消费前先插入记录（insert 成功 = 首次处理）；
 * 重复投递时 insert 因唯一索引冲突失败，即可判断为已处理，跳过业务。
 */
@Data
@TableName("consume_record")
public class ConsumeRecord implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 消息唯一 ID（唯一索引） */
    private String messageId;

    /** 消费状态：PROCESSING / DONE */
    private String status;

    /** 消费结果备注 */
    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
