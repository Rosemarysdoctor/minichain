package com.minichain.purchase.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 拓扑声明
 * <p>
 * Topic 交换机 minichain.order：
 * - routing key purchase.created -> 库存侧预留队列
 * - routing key purchase.ordered -> 库存侧消费，生成入库通知
 */
@Configuration
public class RabbitConfig {

    /** 订单业务 Topic 交换机 */
    public static final String ORDER_EXCHANGE = "minichain.order";

    /** 采购下单 routing key */
    public static final String ROUTING_PURCHASE_ORDERED = "purchase.ordered";

    /** 采购创建 routing key */
    public static final String ROUTING_PURCHASE_CREATED = "purchase.created";

    /** 库存侧消费队列（跨服务骨架：正式部署时应由 minichain-inventory 声明） */
    public static final String INVENTORY_QUEUE = "minichain.inventory.queue";

    @Bean
    public TopicExchange orderExchange() {
        return new TopicExchange(ORDER_EXCHANGE, true, false);
    }

    @Bean
    public Queue inventoryQueue() {
        return new Queue(INVENTORY_QUEUE, true);
    }

    @Bean
    public Binding purchaseOrderedBinding() {
        return BindingBuilder.bind(inventoryQueue()).to(orderExchange()).with(ROUTING_PURCHASE_ORDERED);
    }

    @Bean
    public Binding purchaseCreatedBinding() {
        return BindingBuilder.bind(inventoryQueue()).to(orderExchange()).with(ROUTING_PURCHASE_CREATED);
    }

    /**
     * RabbitTemplate：开启发送端确认回调，发送失败记录日志（配合本地消息表补偿）
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                // 发送失败不中断业务，由 LocalMessageCompensation 定时补偿重发
                org.slf4j.LoggerFactory.getLogger(RabbitConfig.class)
                        .warn("MQ 发送未确认，等待补偿重发，cause={}", cause);
            }
        });
        return template;
    }
}
