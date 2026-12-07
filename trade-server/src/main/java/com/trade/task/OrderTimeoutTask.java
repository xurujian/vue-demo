package com.trade.task;

import com.trade.service.OrderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订单超时任务：定时把超过支付时限仍未支付的订单更新为订单超时
 */
@Slf4j
@Component
public class OrderTimeoutTask {

    @Resource
    private OrderService orderService;

    /**
     * 每分钟扫描一次超时未支付订单，应用启动 10 秒后开始首次执行
     */
    @Scheduled(initialDelay = 10_000, fixedDelay = 60_000)
    public void scanTimeoutOrders() {
        try {
            orderService.markTimeoutOrders();
        } catch (Exception e) {
            // 单次扫描失败不影响后续调度
            log.error("扫描超时未支付订单失败", e);
        }
    }
}
