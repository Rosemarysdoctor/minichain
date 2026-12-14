package com.minichain.purchase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Flowable 审批骨架测试：当前实现恒为直接通过。
 */
class FlowableApprovalServiceTest {

    @Test
    @DisplayName("骨架实现：startApproval 恒返回 true（直接通过）")
    void startApprovalReturnsTrue() {
        FlowableApprovalService service = new FlowableApprovalService(new ObjectMapper());
        assertTrue(service.startApproval(1L));
        assertTrue(service.startApproval(999L));
    }
}
