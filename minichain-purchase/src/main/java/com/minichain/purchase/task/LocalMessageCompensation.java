package com.minichain.purchase.task;

import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.service.LocalMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 本地消息补偿任务（消息防丢单核心）
 * <p>
 * 每 30 秒扫描 INIT 状态消息重发；失败重试次数 +1，达到 5 次置 FAILED 并告警。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocalMessageCompensation {

    private static final int MAX_RETRY = 5;

    private final LocalMessageService localMessageService;

    @Scheduled(fixedDelay = 30_000)
    public void compensate() {
        List<LocalMessage> messages = localMessageService.listInitMessages();
        if (messages.isEmpty()) {
            return;
        }
        log.info("本地消息补偿扫描：待重发 {} 条", messages.size());
        for (LocalMessage msg : messages) {
            try {
                String routingKey = "PURCHASE_ORDERED".equals(msg.getBizType())
                        ? com.minichain.purchase.config.RabbitConfig.ROUTING_PURCHASE_ORDERED
                        : com.minichain.purchase.config.RabbitConfig.ROUTING_PURCHASE_CREATED;
                localMessageService.send(msg, routingKey);
                // 重发不代表消费成功（消费确认才会 CONFIRMED），仅记录重试次数
                localMessageService.markRetried(msg.getId(), MAX_RETRY);
            } catch (Exception e) {
                log.warn("补偿重发失败, messageId={}", msg.getMessageId(), e);
                localMessageService.markRetried(msg.getId(), MAX_RETRY);
            }
        }
    }
}
