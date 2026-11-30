package com.minichain.purchase.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.purchase.entity.ConsumeRecord;
import com.minichain.purchase.mapper.ConsumeRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 消费幂等服务
 * <p>
 * 基于 consume_record 表唯一索引实现「先占位、后处理」：
 * tryConsume 插入记录，插入成功即视为首次处理（返回 true）；
 * 插入因唯一索引冲突失败（DuplicateKeyException）说明该 messageId 已处理过，返回 false 跳过。
 */
@Service
@RequiredArgsConstructor
public class ConsumeRecordService {

    private final ConsumeRecordMapper consumeRecordMapper;

    /**
     * 尝试占用消息处理权：首次返回 true，重复返回 false。
     */
    public boolean tryConsume(String messageId) {
        ConsumeRecord record = new ConsumeRecord();
        record.setMessageId(messageId);
        record.setStatus("PROCESSING");
        try {
            consumeRecordMapper.insert(record);
            return true;
        } catch (DuplicateKeyException e) {
            // 唯一索引冲突 = 已处理过，幂等跳过
            return false;
        }
    }

    /**
     * 标记处理完成
     */
    public void markDone(String messageId) {
        ConsumeRecord record = consumeRecordMapper.selectOne(
                Wrappers.<ConsumeRecord>lambdaQuery().eq(ConsumeRecord::getMessageId, messageId));
        if (record != null) {
            record.setStatus("DONE");
            consumeRecordMapper.updateById(record);
        }
    }
}
