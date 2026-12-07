package com.minichain.purchase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.purchase.entity.OrgSupplier;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface OrgSupplierMapper extends BaseMapper<OrgSupplier> {

    /**
     * 某供应商已绑定的所有老板(组织) ID 列表
     */
    @Select("SELECT org_id AS orgId FROM org_supplier WHERE supplier_id = #{supplierId} AND status = 1")
    List<Long> listOrgIdsBySupplier(@Param("supplierId") Long supplierId);

    /**
     * 某组织(老板)已绑定的供应商列表（含供应商名称）
     */
    @Select("SELECT s.id, s.supplier_name AS supplierName, s.contact, s.phone, " +
            "s.address, os.status, os.create_time AS bindTime " +
            "FROM org_supplier os JOIN supplier s ON s.id = os.supplier_id " +
            "WHERE os.org_id = #{orgId} ORDER BY os.create_time DESC")
    List<Map<String, Object>> listByOrg(@Param("orgId") Long orgId);
}
