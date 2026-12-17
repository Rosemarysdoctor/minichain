package com.minichain.purchase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.purchase.entity.PurchaseOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface PurchaseOrderMapper extends BaseMapper<PurchaseOrder> {

    /**
     * 供应商对账单（按采购单聚合）：采购单数、应付金额、已结算金额
     * 按供应商隔离：只统计该供应商名下的采购单
     */
    @Select("<script>" +
            "SELECT " +
            "COUNT(*) AS orderCount, " +
            "IFNULL(SUM(total_amount), 0) AS totalAmount, " +
            "IFNULL(SUM(CASE WHEN status = 'COMPLETED' THEN total_amount ELSE 0 END), 0) AS settledAmount " +
            "FROM purchase_order " +
            "<where>" +
            "<if test='supplierId != null'> AND supplier_id = #{supplierId}</if>" +
            "<if test='beginDate != null and beginDate != \"\"'> AND DATE(create_time) &gt;= #{beginDate}</if>" +
            "<if test='endDate != null and endDate != \"\"'> AND DATE(create_time) &lt;= #{endDate}</if>" +
            "</where>" +
            "</script>")
    Map<String, Object> statementSummaryBySupplier(@Param("beginDate") String beginDate,
                                                   @Param("endDate") String endDate,
                                                   @Param("supplierId") Long supplierId);

    /**
     * 供应商名下「已完成（已结算）」的采购单数量，用于判定对账单是否已结算
     */
    @Select("<script>" +
            "SELECT COUNT(*) FROM purchase_order " +
            "<where>" +
            "status = 'COMPLETED' " +
            "<if test='supplierId != null'> AND supplier_id = #{supplierId}</if>" +
            "<if test='beginDate != null and beginDate != \"\"'> AND DATE(create_time) &gt;= #{beginDate}</if>" +
            "<if test='endDate != null and endDate != \"\"'> AND DATE(create_time) &lt;= #{endDate}</if>" +
            "</where>" +
            "</script>")
    long countCompletedBySupplier(@Param("beginDate") String beginDate,
                                  @Param("endDate") String endDate,
                                  @Param("supplierId") Long supplierId);
}
