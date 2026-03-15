package com.peerisland.order.scheduler;

import com.peerisland.order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background job that automatically promotes PENDING orders to PROCESSING every 5 minutes.
 */
@Component
public class OrderStatusScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderStatusScheduler.class);

    private final OrderService orderService;

    public OrderStatusScheduler(OrderService orderService) {
        this.orderService = orderService;
    }

    @Scheduled(fixedRate = 5 * 60 * 1000) // Every 5 minutes (300,000 ms)
    public void promotePendingOrdersToProcessing() {
        log.debug("Running scheduled job: Promoting PENDING orders to PROCESSING");
        int count = orderService.promotePendingToProcessing();
        if (count > 0) {
            log.info("Promoted {} PENDING order(s) to PROCESSING", count);
        }
    }
}
