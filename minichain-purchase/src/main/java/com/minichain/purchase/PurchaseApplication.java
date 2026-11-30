package com.minichain.purchase;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 采购服务：订单状态机 + 本地消息表 + MQ 补偿
 */
@SpringBootApplication
@ComponentScan("com.minichain")
@EnableScheduling
@MapperScan("com.minichain.purchase.mapper")
public class PurchaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(PurchaseApplication.class, args);
    }
}
