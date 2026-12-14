package com.minichain.purchase.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.purchase.service.ConsumeRecordService;
import com.minichain.purchase.service.LocalMessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 库存消息消费者测试：幂等占位、缺 messageId 丢弃、异常重投。
 */
class InventoryMessageConsumerTest {

    private LocalMessageService localMessageService;
    private ConsumeRecordService consumeRecordService;
    private InventoryMessageConsumer consumer;

    @BeforeEach
    void setUp() {
        localMessageService = mock(LocalMessageService.class);
        consumeRecordService = mock(ConsumeRecordService.class);
        consumer = new InventoryMessageConsumer(localMessageService, consumeRecordService, new ObjectMapper());
    }

    @Test
    @DisplayName("缺少 messageId 的消息直接丢弃，不做幂等占位")
    void missingMessageIdDropped() {
        consumer.onMessage("{\"bizType\":\"PURCHASE_ORDERED\"}");
        verifyNoInteractions(consumeRecordService, localMessageService);
    }

    @Test
    @DisplayName("空白 messageId 同样丢弃")
    void blankMessageIdDropped() {
        consumer.onMessage("{\"messageId\":\"   \"}");
        verifyNoInteractions(consumeRecordService, localMessageService);
    }

    @Test
    @DisplayName("重复消息：tryConsume 返回 false 时跳过后续处理")
    void duplicateMessageSkipped() {
        when(consumeRecordService.tryConsume("m1")).thenReturn(false);

        consumer.onMessage("{\"messageId\":\"m1\",\"bizType\":\"PURCHASE_ORDERED\"}");

        verify(consumeRecordService, never()).markDone(anyString());
        verify(localMessageService, never()).markConfirmed(anyString());
    }

    @Test
    @DisplayName("正常消费：占位成功后 markDone + markConfirmed")
    void consumeSuccess() {
        when(consumeRecordService.tryConsume("m1")).thenReturn(true);

        consumer.onMessage("{\"messageId\":\"m1\",\"bizType\":\"PURCHASE_ORDERED\",\"bizId\":\"1\"}");

        verify(consumeRecordService).tryConsume("m1");
        verify(consumeRecordService).markDone("m1");
        verify(localMessageService).markConfirmed("m1");
    }

    @Test
    @DisplayName("非法 JSON：抛异常触发 MQ 重新投递")
    void invalidJsonRethrown() {
        RuntimeException e = assertThrows(RuntimeException.class, () -> consumer.onMessage("not-a-json"));
        assertTrue(e.getMessage().contains("消费失败"));
    }

    @Test
    @DisplayName("业务处理失败：不确认本地消息，抛异常等待重投")
    void processingFailureRethrown() {
        when(consumeRecordService.tryConsume("m1")).thenReturn(true);
        doThrow(new RuntimeException("db down")).when(consumeRecordService).markDone("m1");

        RuntimeException e = assertThrows(RuntimeException.class,
                () -> consumer.onMessage("{\"messageId\":\"m1\"}"));
        assertTrue(e.getMessage().contains("消费失败"));
        verify(localMessageService, never()).markConfirmed(anyString());
    }
}
