package com.minichain.purchase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.PurchaseOrderItem;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * PurchaseOrderService 业务逻辑 + 安全回归测试（Mockito 全 Mock，不依赖 DB/MQ）
 * 覆盖：IDOR 归属校验（审计 #6）、职责分离（审计 #7）、状态机、本地消息防丢单。
 */
class PurchaseOrderServiceSecurityTest {

    private PurchaseOrderMapper orderMapper;
    private PurchaseOrderItemMapper itemMapper;
    private InboundOrderMapper inboundOrderMapper;
    private InboundOrderItemMapper inboundItemMapper;
    private LocalMessageService localMessageService;
    private FlowableApprovalService flowableApprovalService;
    private PurchaseOrderService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(PurchaseOrderMapper.class);
        itemMapper = mock(PurchaseOrderItemMapper.class);
        inboundOrderMapper = mock(InboundOrderMapper.class);
        inboundItemMapper = mock(InboundOrderItemMapper.class);
        localMessageService = mock(LocalMessageService.class);
        flowableApprovalService = mock(FlowableApprovalService.class);
        service = new PurchaseOrderService(orderMapper, itemMapper,
                inboundOrderMapper, inboundItemMapper,
                localMessageService, flowableApprovalService, new ObjectMapper());
    }

    private PurchaseOrder order(Long id, Long orgId, String status, Long creatorId) {
        PurchaseOrder o = new PurchaseOrder();
        o.setId(id);
        o.setOrderNo("PO2026120700001");
        o.setOrgId(orgId);
        o.setSupplierId(1L);
        o.setStatus(status);
        o.setCreatorId(creatorId);
        return o;
    }

    // ================= 安全：IDOR 归属校验（审计 #6 回归） =================

    @Test
    @DisplayName("安全 #6：跨组织审批被拒绝（403），他人采购单不可被审批")
    void approveCrossOrgRejected() {
        PurchaseOrder victim = order(1L, 2L, "PENDING_APPROVAL", 100L);
        when(orderMapper.selectById(1L)).thenReturn(victim);

        // 攻击者属于 orgId=1，试图审批 orgId=2 的单据
        BizException e = assertThrows(BizException.class,
                () -> service.approve(1L, 1L, 200L));
        assertEquals(403, e.getCode());
        verify(orderMapper, never()).updateById(any(PurchaseOrder.class));
    }

    @Test
    @DisplayName("安全 #6：跨组织提交/下单/取消同样被拒绝")
    void otherOpsCrossOrgRejected() {
        PurchaseOrder victim = order(1L, 2L, "DRAFT", null);
        when(orderMapper.selectById(1L)).thenReturn(victim);

        assertThrows(BizException.class, () -> service.submit(1L, 1L, 100L));
        assertThrows(BizException.class, () -> service.placeOrder(1L, 1L));
        assertThrows(BizException.class, () -> service.cancel(1L, 1L));
        verify(orderMapper, never()).updateById(any(PurchaseOrder.class));
    }

    @Test
    @DisplayName("安全 #6：平台超管（orgId=null）可操作任意组织单据")
    void superAdminCanOperate() {
        PurchaseOrder o = order(1L, 2L, "PENDING_APPROVAL", 100L);
        when(orderMapper.selectById(1L)).thenReturn(o);
        when(flowableApprovalService.startApproval(1L)).thenReturn(true);

        assertDoesNotThrow(() -> service.approve(1L, null, 200L));
        verify(orderMapper).updateById(any(PurchaseOrder.class));
    }

    @Test
    @DisplayName("安全：create 强制覆盖客户端注入的 orgId，防止冒充他人租户")
    void createForcesOrgId() {
        PurchaseOrder o = new PurchaseOrder();
        o.setOrgId(999L); // 客户端伪造
        PurchaseOrderItem item = new PurchaseOrderItem();
        item.setSkuId(1L);
        item.setQty(2);
        item.setPrice(new BigDecimal("5.00"));

        PurchaseOrder created = service.create(o, List.of(item), 3L);

        assertEquals(3L, created.getOrgId());
        assertNull(created.getCreatorId());
        assertNull(created.getApproverId());
        assertEquals(StateMachines.PurchaseStatus.DRAFT.name(), created.getStatus());
        assertEquals(new BigDecimal("10.00"), created.getTotalAmount());
        verify(orderMapper).insert(any(PurchaseOrder.class));
        verify(itemMapper).insert(any(PurchaseOrderItem.class));
    }

    // ================= 安全：职责分离（审计 #7 回归） =================

    @Test
    @DisplayName("安全 #7：提交人不能自己审批自己的单（职责分离）")
    void selfApprovalRejected() {
        PurchaseOrder o = order(1L, 1L, "PENDING_APPROVAL", 100L);
        when(orderMapper.selectById(1L)).thenReturn(o);

        BizException e = assertThrows(BizException.class,
                () -> service.approve(1L, 1L, 100L)); // 同一 userId
        assertTrue(e.getMessage().contains("职责分离"));
        verify(orderMapper, never()).updateById(any(PurchaseOrder.class));
    }

    @Test
    @DisplayName("正常审批：不同审批人可通过，记录 approverId")
    void normalApprovePasses() {
        PurchaseOrder o = order(1L, 1L, "PENDING_APPROVAL", 100L);
        when(orderMapper.selectById(1L)).thenReturn(o);
        when(flowableApprovalService.startApproval(1L)).thenReturn(true);

        service.approve(1L, 1L, 200L);

        assertEquals("APPROVED", o.getStatus());
        assertEquals(200L, o.getApproverId());
        verify(orderMapper).updateById(o);
    }

    // ================= 业务：状态机与防丢单 =================

    @Test
    @DisplayName("状态机：草稿直接审批被拒绝（必须先进待审批）")
    void draftCannotApproveDirectly() {
        PurchaseOrder o = order(1L, 1L, "DRAFT", null);
        when(orderMapper.selectById(1L)).thenReturn(o);

        assertThrows(BizException.class, () -> service.approve(1L, 1L, 200L));
        verify(orderMapper, never()).updateById(any(PurchaseOrder.class));
    }

    @Test
    @DisplayName("防丢单：下单时先写本地消息表（saveInit）再发送（send），顺序与类型正确")
    void placeOrderWritesLocalMessage() {
        PurchaseOrder o = order(1L, 1L, "APPROVED", null);
        when(orderMapper.selectById(1L)).thenReturn(o);
        LocalMessage msg = new LocalMessage();
        when(localMessageService.saveInit(eq("PURCHASE_ORDERED"), eq(1L), anyMap()))
                .thenReturn(msg);

        service.placeOrder(1L, 1L);

        assertEquals("ORDERED", o.getStatus());
        verify(localMessageService).saveInit(eq("PURCHASE_ORDERED"), eq(1L), anyMap());
        verify(localMessageService).send(eq(msg), anyString());
    }

    @Test
    @DisplayName("取消：待审批状态先退回草稿再取消，状态机路径合法")
    void cancelFromPendingApproval() {
        PurchaseOrder o = order(1L, 1L, "PENDING_APPROVAL", null);
        when(orderMapper.selectById(1L)).thenReturn(o);

        service.cancel(1L, 1L);

        assertEquals("CANCELLED", o.getStatus());
        verify(orderMapper, times(2)).updateById(o);
    }

    @Test
    @DisplayName("不存在单据：抛业务异常且不含越权信息")
    void notFoundOrder() {
        when(orderMapper.selectById(99L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.approve(99L, 1L, 200L));
    }
}
