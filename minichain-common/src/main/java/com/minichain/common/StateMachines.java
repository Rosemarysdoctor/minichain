package com.minichain.common;

/**
 * 单据状态机（对应 SRS 4.2）
 * 所有状态变更必须记录操作日志。
 */
public final class StateMachines {

    private StateMachines() {
    }

    /** 采购单状态 */
    public enum PurchaseStatus {
        DRAFT("草稿"), PENDING_APPROVAL("待审批"), APPROVED("已审批"),
        ORDERED("已下单"), PARTIAL_ARRIVED("部分到货"), COMPLETED("已完成"), CANCELLED("已取消");

        public final String label;

        PurchaseStatus(String label) {
            this.label = label;
        }
    }

    /** 入库单状态 */
    public enum InboundStatus {
        WAIT_RECEIVE("待收货"), RECEIVING("收货中"), PUTAWAY("已上架"), FINISHED("已入库");

        public final String label;

        InboundStatus(String label) {
            this.label = label;
        }
    }

    /** 出库单状态 */
    public enum OutboundStatus {
        WAIT_PICK("待拣货"), PICKING("拣货中"), WAIT_REVIEW("待复核"), SHIPPED("已发货"), CANCELLED("已取消");

        public final String label;

        OutboundStatus(String label) {
            this.label = label;
        }
    }

    /** 报损单状态 */
    public enum LossStatus {
        PENDING_APPROVAL("待审批"), APPROVED("已审批"), PROCESSED("已处理");

        public final String label;

        LossStatus(String label) {
            this.label = label;
        }
    }

    /** 盘点单状态 */
    public enum StocktakeStatus {
        WAIT_COUNT("待盘点"), COUNTING("盘点中"), WAIT_REVIEW("待复核"), FINISHED("已完成");

        public final String label;

        StocktakeStatus(String label) {
            this.label = label;
        }
    }

    /**
     * 采购单合法状态流转校验
     */
    public static void checkPurchaseTransition(PurchaseStatus from, PurchaseStatus to) {
        boolean legal = switch (from) {
            case DRAFT -> to == PurchaseStatus.PENDING_APPROVAL || to == PurchaseStatus.CANCELLED;
            case PENDING_APPROVAL -> to == PurchaseStatus.APPROVED || to == PurchaseStatus.DRAFT;
            case APPROVED -> to == PurchaseStatus.ORDERED || to == PurchaseStatus.CANCELLED;
            case ORDERED -> to == PurchaseStatus.PARTIAL_ARRIVED || to == PurchaseStatus.COMPLETED;
            case PARTIAL_ARRIVED -> to == PurchaseStatus.COMPLETED;
            default -> false;
        };
        if (!legal) {
            throw new BizException("非法状态流转: " + from + " -> " + to);
        }
    }
}
