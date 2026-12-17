package com.minichain.purchase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.purchase.entity.InboundOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface InboundOrderMapper extends BaseMapper<InboundOrder> {

    /**
     * 商户端「待收货」入库单列表：按组织隔离。
     * <p>
     * inbound_order 表本身无 org_id，通过关联采购单 purchase_order.org_id 过滤；
     * 只查状态 WAIT_RECEIVE 的入库单，并带上采购单号与金额便于展示。
     */
    @Select("<script>" +
            "SELECT io.id, io.inbound_no AS inboundNo, io.purchase_order_id AS purchaseOrderId, " +
            "io.supplier_id AS supplierId, io.status, io.remark, io.create_time AS createTime, " +
            "po.order_no AS orderNo, po.total_amount AS totalAmount, " +
            "s.supplier_name AS supplierName " +
            "FROM inbound_order io " +
            "LEFT JOIN purchase_order po ON po.id = io.purchase_order_id " +
            "LEFT JOIN supplier s ON s.id = io.supplier_id " +
            "<where>" +
            "io.status = 'WAIT_RECEIVE' " +
            "<if test='orgId != null'> AND po.org_id = #{orgId}</if>" +
            "</where>" +
            "ORDER BY io.create_time DESC" +
            "</script>")
    List<Map<String, Object>> listPendingByOrg(@Param("orgId") Long orgId);
}
