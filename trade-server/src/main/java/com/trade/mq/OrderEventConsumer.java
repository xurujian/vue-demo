package com.trade.mq;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OrderEventConsumer {

    @RabbitListener(queues = RabbitMqConfig.ORDER_CREATED_QUEUE)
    public void handleOrderCreated(OrderCreatedEvent event) {
        log.info("MQ 消费订单创建事件：订单号={}，用户={}，金额={}",
                event.getOrderNo(), event.getUserId(), event.getTotalAmount());
    }
}
