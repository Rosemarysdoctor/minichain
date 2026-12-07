package com.minichain.user.dto;

import lombok.Data;

/**
 * 老板自助注册请求：创建新组织 + 老板账号 + 默认仓库
 */
@Data
public class RegisterRequest {

    /** 组织/公司名称 */
    private String orgName;

    /** 联系人 */
    private String contact;

    /** 联系电话 */
    private String phone;

    /** 登录账号 */
    private String username;

    /** 登录密码 */
    private String password;

    /** 默认仓库名称（可选，缺省用「默认仓库」） */
    private String warehouseName;
}
