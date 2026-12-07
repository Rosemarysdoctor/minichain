package com.minichain.user.dto;

import lombok.Data;

/**
 * 供应商自助注册请求：创建供应商主数据 + 供应商登录账号
 */
@Data
public class SupplierRegisterRequest {

    /** 供应商名称 */
    private String supplierName;

    /** 联系人 */
    private String contact;

    /** 联系电话 */
    private String phone;

    /** 地址 */
    private String address;

    /** 登录账号 */
    private String username;

    /** 登录密码 */
    private String password;
}
