package com.minichain.purchase.task;

import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.service.LocalMessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 本地消息补偿任务测试：空扫描短路、按 bizType 选择 routingKey、发送失败仍记录重试。
 */
class LocalMessageCompensationTest {

    private LocalMessageService localMessageService;
    private LocalMessageCompensation task;

    @BeforeEach
    void setUp() {
        localMessageService = mock(LocalMessageService.class);
        task = new LocalMessageCompensation(localMessageService);
    }

    private LocalMessage msg(long id, String messageId, String bizType) {
        LocalMessage m = new LocalMessage();
        m.setId(id);
        m.setMessageId(messageId);
        m.setBizType(bizType);
        return m;
    }

    @Test
    @DisplayName("无 INIT 消息时直接返回，不重发")
    void emptyScanDoesNothing() {
        when(localMessageService.listInitMessages()).thenReturn(List.of());

        task.compensate();

        verify(localMessageService, never()).send(any(LocalMessage.class), anyString());
        verify(localMessageService, never()).markRetried(anyLong(), anyInt());
    }

    @Test
    @DisplayName("不同 bizType 使用不同 routingKey，两条消息各记一次重试")
    void twoMessagesDifferentRoutingKeys() {
        when(localMessageService.listInitMessages()).thenReturn(List.of(
                msg(1L, "m1", "PURCHASE_ORDERED"),
                msg(2L, "m2", "PURCHASE_CREATED")));

        task.compensate();

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(localMessageService, times(2)).send(any(LocalMessage.class), keys.capture());
        assertNotEquals(keys.getAllValues().get(0), keys.getAllValues().get(1));
        verify(localMessageService, times(2)).markRetried(anyLong(), eq(5));
    }

    @Test
    @DisplayName("重发失败被捕获，仍记录重试次数，不影响其它消息")
    void sendFailureStillRetried() {
        when(localMessageService.listInitMessages())
                .thenReturn(List.of(msg(1L, "m1", "PURCHASE_ORDERED")));
        doThrow(new RuntimeException("mq down"))
                .when(localMessageService).send(any(LocalMessage.class), anyString());

        assertDoesNotThrow(() -> task.compensate());

        verify(localMessageService).markRetried(eq(1L), eq(5));
    }
}
