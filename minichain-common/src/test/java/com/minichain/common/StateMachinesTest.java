package com.minichain.common;

import com.minichain.common.StateMachines.PurchaseStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 单据状态机单元测试（SRS 4.2）
 * 覆盖采购单全部合法流转路径与典型非法流转。
 */
class StateMachinesTest {

    private void assertLegal(PurchaseStatus from, PurchaseStatus to) {
        assertDoesNotThrow(() -> StateMachines.checkPurchaseTransition(from, to),
                from + " -> " + to + " 应为合法流转");
    }

    private void assertIllegal(PurchaseStatus from, PurchaseStatus to) {
        BizException e = assertThrows(BizException.class,
                () -> StateMachines.checkPurchaseTransition(from, to));
        assertTrue(e.getMessage().contains("非法状态流转"));
    }

    @Test
    @DisplayName("合法：草稿可提交审批或取消")
    void draftTransitions() {
        assertLegal(PurchaseStatus.DRAFT, PurchaseStatus.PENDING_APPROVAL);
        assertLegal(PurchaseStatus.DRAFT, PurchaseStatus.CANCELLED);
    }

    @Test
    @DisplayName("合法：待审批可通过或退回草稿")
    void pendingApprovalTransitions() {
        assertLegal(PurchaseStatus.PENDING_APPROVAL, PurchaseStatus.APPROVED);
        assertLegal(PurchaseStatus.PENDING_APPROVAL, PurchaseStatus.DRAFT);
    }

    @Test
    @DisplayName("合法：已审批可下单或取消")
    void approvedTransitions() {
        assertLegal(PurchaseStatus.APPROVED, PurchaseStatus.ORDERED);
        assertLegal(PurchaseStatus.APPROVED, PurchaseStatus.CANCELLED);
    }

    @Test
    @DisplayName("合法：已下单可部分到货或直接完成；部分到货只能完成")
    void orderedTransitions() {
        assertLegal(PurchaseStatus.ORDERED, PurchaseStatus.PARTIAL_ARRIVED);
        assertLegal(PurchaseStatus.ORDERED, PurchaseStatus.COMPLETED);
        assertLegal(PurchaseStatus.PARTIAL_ARRIVED, PurchaseStatus.COMPLETED);
    }

    @Test
    @DisplayName("非法：草稿不能直接审批通过 / 直接下单（防止跳审批）")
    void draftCannotSkipApproval() {
        assertIllegal(PurchaseStatus.DRAFT, PurchaseStatus.APPROVED);
        assertIllegal(PurchaseStatus.DRAFT, PurchaseStatus.ORDERED);
    }

    @Test
    @DisplayName("非法：待审批不能直接取消（必须先退回草稿）")
    void pendingCannotCancelDirectly() {
        assertIllegal(PurchaseStatus.PENDING_APPROVAL, PurchaseStatus.CANCELLED);
    }

    @Test
    @DisplayName("非法：终态（已完成/已取消）不允许任何流转")
    void terminalStatesAreFinal() {
        for (PurchaseStatus to : PurchaseStatus.values()) {
            assertIllegal(PurchaseStatus.COMPLETED, to);
            assertIllegal(PurchaseStatus.CANCELLED, to);
        }
    }

    @Test
    @DisplayName("非法：状态不可回退（已下单不能退回待审批）")
    void noBackwardTransition() {
        assertIllegal(PurchaseStatus.ORDERED, PurchaseStatus.PENDING_APPROVAL);
        assertIllegal(PurchaseStatus.APPROVED, PurchaseStatus.PENDING_APPROVAL);
        assertIllegal(PurchaseStatus.COMPLETED, PurchaseStatus.PARTIAL_ARRIVED);
    }

    @Test
    @DisplayName("五类单据状态枚举齐全且带中文标签")
    void allEnumsPresent() {
        assertEquals(7, PurchaseStatus.values().length);
        assertEquals(4, StateMachines.InboundStatus.values().length);
        assertEquals(5, StateMachines.OutboundStatus.values().length);
        assertEquals(3, StateMachines.LossStatus.values().length);
        assertEquals(4, StateMachines.StocktakeStatus.values().length);
        assertEquals("待审批", PurchaseStatus.PENDING_APPROVAL.label);
    }
}
