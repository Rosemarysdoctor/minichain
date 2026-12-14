package com.minichain.purchase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.mapper.LocalMessageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * LocalMessageService（本地消息表防丢单）单元测试
 */
class LocalMessageServiceTest {

    private LocalMessageMapper messageMapper;
    private RabbitTemplate rabbitTemplate;
    private LocalMessageService service;

    @BeforeEach
    void setUp() {
        messageMapper = mock(LocalMessageMapper.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        service = new LocalMessageService(messageMapper, rabbitTemplate, new ObjectMapper());
    }

    @Test
    @DisplayName("saveInit：生成唯一 messageId，状态 INIT，payload 序列化为 JSON")
    void saveInit() {
        LocalMessage msg = service.saveInit("PURCHASE_ORDERED", 1L, Map.of("orderId", 1));

        assertNotNull(msg.getMessageId());
        assertEquals("PURCHASE_ORDERED", msg.getBizType());
        assertEquals(1L, msg.getBizId());
        assertEquals("INIT", msg.getStatus());
        assertEquals(0, msg.getRetryCount());
        assertTrue(msg.getPayload().contains("orderId"));
        verify(messageMapper).insert(msg);
    }

    @Test
    @DisplayName("两次 saveInit 的 messageId 不重复（UUID）")
    void messageIdUnique() {
        LocalMessage m1 = service.saveInit("T", 1L, Map.of());
        LocalMessage m2 = service.saveInit("T", 2L, Map.of());
        assertNotEquals(m1.getMessageId(), m2.getMessageId());
    }

    @Test
    @DisplayName("send 成功：向交换机发送包含 messageId 的信封")
    void sendSuccess() {
        LocalMessage msg = new LocalMessage();
        msg.setMessageId("mid-1");
        msg.setBizType("PURCHASE_ORDERED");
        msg.setBizId(1L);
        msg.setPayload("{}");

        service.send(msg, "rk");

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(rabbitTemplate).convertAndSend(anyString(), eq("rk"), captor.capture());
        assertTrue(captor.getValue().contains("mid-1"));
        assertTrue(captor.getValue().contains("PURCHASE_ORDERED"));
    }

    @Test
    @DisplayName("send 失败：吞掉异常不抛出（消息已落库，交补偿任务重发）")
    void sendFailureSwallowed() {
        LocalMessage msg = new LocalMessage();
        msg.setMessageId("mid-1");
        msg.setPayload("{}");
        doThrow(new RuntimeException("MQ down")).when(rabbitTemplate)
                .convertAndSend(anyString(), anyString(), anyString());

        assertDoesNotThrow(() -> service.send(msg, "rk"));
    }

    @Test
    @DisplayName("markConfirmed：存在则置 CONFIRMED，不存在不操作")
    void markConfirmed() {
        LocalMessage msg = new LocalMessage();
        msg.setStatus("INIT");
        when(messageMapper.selectOne(any())).thenReturn(msg);

        service.markConfirmed("mid-1");

        assertEquals("CONFIRMED", msg.getStatus());
        verify(messageMapper).updateById(msg);

        when(messageMapper.selectOne(any())).thenReturn(null);
        service.markConfirmed("ghost");
        verify(messageMapper, times(1)).updateById(any(LocalMessage.class));
    }

    @Test
    @DisplayName("markRetried：重试次数 +1；达到上限置 FAILED")
    void markRetried() {
        LocalMessage msg = new LocalMessage();
        msg.setRetryCount(0);
        msg.setStatus("INIT");
        when(messageMapper.selectById(1L)).thenReturn(msg);

        service.markRetried(1L, 5);
        assertEquals(1, msg.getRetryCount());
        assertEquals("INIT", msg.getStatus());

        msg.setRetryCount(4);
        service.markRetried(1L, 5);
        assertEquals(5, msg.getRetryCount());
        assertEquals("FAILED", msg.getStatus());
    }

    @Test
    @DisplayName("markRetried：消息不存在安全返回")
    void markRetriedNotFound() {
        when(messageMapper.selectById(99L)).thenReturn(null);
        assertDoesNotThrow(() -> service.markRetried(99L, 5));
        verify(messageMapper, never()).updateById(any(LocalMessage.class));
    }

    @Test
    @DisplayName("listInitMessages：查询待补偿消息")
    void listInit() {
        when(messageMapper.selectList(any())).thenReturn(List.of(new LocalMessage()));
        assertEquals(1, service.listInitMessages().size());
    }
}
