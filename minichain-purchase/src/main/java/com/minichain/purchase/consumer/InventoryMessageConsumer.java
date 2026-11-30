package com.minichain.purchase.consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.purchase.config.RabbitConfig;
import com.minichain.purchase.service.ConsumeRecordService;
import com.minichain.purchase.service.LocalMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 库存消息消费者（跨服务骨架：正式部署时应迁移到 minichain-inventory）
 * <p>
 * 消费 purchase.ordered 消息 -> 执行库存侧业务（生成收货通知等）-> 确认后置 CONFIRMED。
 * 幂等：consume_record 表 message_id 唯一索引保证同一消息只处理一次。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryMessageConsumer {

    private final LocalMessageService localMessageService;
    private final ConsumeRecordService consumeRecordService;
    private final ObjectMapper objectMapper;

    @RabbitListener(queues = RabbitConfig.INVENTORY_QUEUE)
    public void onMessage(String payload) {
        try {
            JsonNode node = objectMapper.readTree(payload);
            String messageId = node.path("messageId").asText(null);
            if (messageId == null || messageId.isBlank()) {
                log.warn("消息缺少 messageId，丢弃: {}", payload);
                return;
            }

            // ===== 幂等校验：先占位，重复消息直接跳过 =====
            if (!consumeRecordService.tryConsume(messageId)) {
                log.info("消息已处理，幂等跳过, messageId={}", messageId);
                return;
            }

            // TODO 库存侧核心业务：根据 bizType 分发处理
            //  - PURCHASE_ORDERED: 通知仓库准备收货（生成收货预通知）
            //  - PURCHASE_CREATED: 采购需求预估
            log.info("处理库存侧消息, bizType={}, bizId={}",
                    node.path("bizType").asText(), node.path("bizId").asText());

            // 标记消费完成 + 确认本地消息
            consumeRecordService.markDone(messageId);
            localMessageService.markConfirmed(messageId);
        } catch (Exception e) {
            // 抛出异常触发 MQ 重新投递；超过最大重试次数后由补偿任务置 FAILED
            log.error("消费失败，等待重新投递", e);
            throw new RuntimeException("消费失败", e);
        }
    }
}
