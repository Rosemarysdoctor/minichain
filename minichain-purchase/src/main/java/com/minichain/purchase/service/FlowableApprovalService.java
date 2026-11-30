package com.minichain.purchase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Flowable 审批流服务骨架
 * <p>
 * TODO 扩展点（接入时）：
 * 1. pom 中放开 flowable-spring-boot-starter 依赖；
 * 2. resources/processes/ 下放置 purchase-approval.bpmn20.xml 流程定义；
 * 3. 接入后此 Service 注入 RepositoryService / RuntimeService / TaskService，
 *    用 runtimeService.startProcessInstanceByKey("purchaseApproval",
 *        String.valueOf(orderId), variables) 启动流程实例；
 * 4. 审批通过回调中再执行状态机流转 APPROVED。
 * 当前未接入 Flowable，approve() 直接完成状态流转。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowableApprovalService {

    // TODO 接入 Flowable 后启用：
    // private final RepositoryService repositoryService;
    // private final RuntimeService runtimeService;

    private final ObjectMapper objectMapper;

    /**
     * 发起采购单审批（骨架：直接返回通过）
     *
     * @param orderId 采购单 ID
     * @return true 表示审批通过
     */
    public boolean startApproval(Long orderId) {
        log.info("发起采购审批流程（骨架实现，直接通过）, orderId={}", orderId);
        // TODO 实际实现：
        // Deployment deployment = repositoryService.createDeployment()
        //         .addClasspathResource("processes/purchase-approval.bpmn20.xml").deploy();
        // ProcessInstance instance = runtimeService.startProcessInstanceByKey(
        //         "purchaseApproval", String.valueOf(orderId),
        //         Map.of("orderId", orderId, "amount", totalAmount));
        return true;
    }
}
