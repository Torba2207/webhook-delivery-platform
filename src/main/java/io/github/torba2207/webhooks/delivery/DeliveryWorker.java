package io.github.torba2207.webhooks.delivery;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls the queue and processes each delivery on its own virtual thread. It never claims more deliveries than it can
 * start immediately, so leases are not spent on waiting.
 */
@Component
@ConditionalOnBooleanProperty("webhooks.delivery.worker-enabled")
class DeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(DeliveryWorker.class);

    private final DeliveryQueue queue;
    private final DeliveryProcessor processor;
    private final Duration lease;
    private final Duration shutdownTimeout;
    private final Semaphore slots;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    DeliveryWorker(DeliveryQueue queue, DeliveryProcessor processor, DeliveryProperties properties) {
        this.queue = queue;
        this.processor = processor;
        this.lease = properties.lease();
        this.shutdownTimeout = properties.timeout().plusSeconds(5);
        this.slots = new Semaphore(properties.concurrency());
    }

    /** Keeps claiming while the queue has due deliveries, then waits for the next poll. */
    @Scheduled(fixedDelayString = "${webhooks.delivery.poll-interval}")
    void poll() throws InterruptedException {
        while (!executor.isShutdown()) {
            slots.acquire();
            int free = 1 + slots.drainPermits();
            int started = 0;
            try {
                List<ClaimedDelivery> deliveries = queue.claim(free, Instant.now(), lease);
                for (ClaimedDelivery delivery : deliveries) {
                    executor.execute(() -> process(delivery));
                    started++;
                }
            } finally {
                slots.release(free - started);
            }
            if (started < free) {
                return;
            }
        }
    }

    private void process(ClaimedDelivery delivery) {
        try {
            processor.process(delivery);
        } catch (RuntimeException e) {
            log.error("Delivery {} will be picked up again after its lease expires", delivery.id(), e);
        } finally {
            slots.release();
        }
    }

    /** Lets running requests finish. Anything left is picked up by another worker after the lease expires. */
    @PreDestroy
    void shutdown() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
            log.warn("Some deliveries did not finish before shutdown");
        }
    }
}
