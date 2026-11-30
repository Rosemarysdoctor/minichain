package com.minichain.purchase.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.mapper.LocalMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * 本地消息表服务（防丢单核心）
 * <p>
 * 模式：业务变更与消息写入同一事务 -> 消息先落库（INIT）-> 发送 MQ -> 消费确认（CONFIRMED）；
 * 发送失败不回滚业务，由定时补偿任务重发。
 */
@Service
@RequiredArgsConstructor
public class LocalMessageService {

    private final LocalMessageMapper messageMapper;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 新建 INIT 消息（与业务变更放在同一个 @Transactional 中调用，保证原子性）
     */
    @SneakyThrows
    public LocalMessage saveInit(String bizType, Long bizId, Object payload) {
        LocalMessage msg = new LocalMessage();
        msg.setMessageId(UUID.randomUUID().toString());
        msg.setBizType(bizType);
        msg.setBizId(bizId);
        msg.setPayload(objectMapper.writeValueAsString(payload));
        msg.setStatus("INIT");
        msg.setRetryCount(0);
        messageMapper.insert(msg);
        return msg;
    }

    /**
     * 首次发送：MQ 发送失败时吞掉异常，交由补偿任务重发。
     * 发送内容为信封结构（messageId/bizType/bizId/payload），便于消费方幂等确认。
     */
    public void send(LocalMessage msg, String routingKey) {
        try {
            String envelope = objectMapper.createObjectNode()
                    .put("messageId", msg.getMessageId())
                    .put("bizType", msg.getBizType())
                    .put("bizId", msg.getBizId())
                    .put("payload", msg.getPayload())
                    .toString();
            rabbitTemplate.convertAndSend(
                    com.minichain.purchase.config.RabbitConfig.ORDER_EXCHANGE, routingKey, envelope);
        } catch (Exception e) {
            // 发送失败不抛出：消息已落库为 INIT，等补偿任务重发
        }
    }

    /** 消费方确认成功 -> CONFIRMED */
    public void markConfirmed(String messageId) {
        LocalMessage msg = getByMessageId(messageId);
        if (msg != null) {
            msg.setStatus("CONFIRMED");
            messageMapper.updateById(msg);
        }
    }

    /** 补偿失败 -> 重试次数 +1，超过上限置 FAILED */
    public void markRetried(Long id, int maxRetry) {
        LocalMessage msg = messageMapper.selectById(id);
        if (msg == null) {
            return;
        }
        int retry = msg.getRetryCount() == null ? 0 : msg.getRetryCount() + 1;
        msg.setRetryCount(retry);
        if (retry >= maxRetry) {
            msg.setStatus("FAILED");
            // TODO 置 FAILED 后应触发告警通知（邮件/钉钉/企微）
        }
        messageMapper.updateById(msg);
    }

    /** 扫描待补偿消息 */
    public List<LocalMessage> listInitMessages() {
        return messageMapper.selectList(Wrappers.<LocalMessage>lambdaQuery()
                .eq(LocalMessage::getStatus, "INIT")
                .lt(LocalMessage::getRetryCount, 5)
                .orderByAsc(LocalMessage::getCreateTime));
    }

    private LocalMessage getByMessageId(String messageId) {
        return messageMapper.selectOne(Wrappers.<LocalMessage>lambdaQuery()
                .eq(LocalMessage::getMessageId, messageId));
    }
}
