package com.minichain.purchase.service;

import com.minichain.purchase.entity.ConsumeRecord;
import com.minichain.purchase.mapper.ConsumeRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * ConsumeRecordService（消费幂等）单元测试
 */
class ConsumeRecordServiceTest {

    private ConsumeRecordMapper mapper;
    private ConsumeRecordService service;

    @BeforeEach
    void setUp() {
        mapper = mock(ConsumeRecordMapper.class);
        service = new ConsumeRecordService(mapper);
    }

    @Test
    @DisplayName("首次消费：插入占位成功，返回 true")
    void firstConsumeAllowed() {
        assertTrue(service.tryConsume("mid-1"));
        verify(mapper).insert(any(ConsumeRecord.class));
    }

    @Test
    @DisplayName("重复消费：唯一索引冲突，返回 false（幂等跳过）")
    void duplicateConsumeRejected() {
        when(mapper.insert(any(ConsumeRecord.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry"));

        assertFalse(service.tryConsume("mid-1"));
    }

    @Test
    @DisplayName("markDone：存在记录置 DONE，不存在不操作")
    void markDone() {
        ConsumeRecord record = new ConsumeRecord();
        record.setStatus("PROCESSING");
        when(mapper.selectOne(any())).thenReturn(record);

        service.markDone("mid-1");

        assertEquals("DONE", record.getStatus());
        verify(mapper).updateById(record);

        when(mapper.selectOne(any())).thenReturn(null);
        service.markDone("ghost");
        verify(mapper, times(1)).updateById(any(ConsumeRecord.class));
    }
}
