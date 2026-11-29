package com.athilaf.portfolio.inventory.domain;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryServiceTest {

    @Test
    void reserve_succeeds_and_decrements_available_quantity() {
        InventoryService service = new InventoryService();
        service.seed("SKU-1", 10);

        ReservationResult result = service.reserve("SKU-1", 4);

        assertThat(result.outcome()).isEqualTo(ReservationResult.Outcome.SUCCESS);
        assertThat(result.remainingQuantity()).isEqualTo(6);
        assertThat(service.getStock("SKU-1").availableQuantity()).isEqualTo(6);
    }

    @Test
    void reserve_fails_without_mutating_state_when_insufficient_stock() {
        InventoryService service = new InventoryService();
        service.seed("SKU-1", 3);

        ReservationResult result = service.reserve("SKU-1", 5);

        assertThat(result.outcome()).isEqualTo(ReservationResult.Outcome.INSUFFICIENT_STOCK);
        assertThat(result.remainingQuantity()).isEqualTo(3);
        assertThat(service.getStock("SKU-1").availableQuantity()).isEqualTo(3);
    }

    @Test
    void release_increments_available_quantity() {
        InventoryService service = new InventoryService();
        service.seed("SKU-1", 10);
        service.reserve("SKU-1", 4);

        ReservationResult result = service.release("SKU-1", 2);

        assertThat(result.outcome()).isEqualTo(ReservationResult.Outcome.SUCCESS);
        assertThat(result.remainingQuantity()).isEqualTo(8);
    }

    @Test
    void getStock_unknown_sku_throws() {
        InventoryService service = new InventoryService();

        assertThatThrownBy(() -> service.getStock("NOPE"))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void version_increments_on_every_successful_mutation() {
        InventoryService service = new InventoryService();
        service.seed("SKU-1", 10);

        service.reserve("SKU-1", 1);
        service.release("SKU-1", 1);

        assertThat(service.getStock("SKU-1").version()).isEqualTo(2);
    }

    /**
     * The test that actually matters: 50 threads race to reserve 1 unit
     * each from a stock of 20. Without the compare-and-swap retry loop,
     * concurrent reads of the same "current" record would let more than 20
     * succeed (overselling) or silently lose updates. Exactly 20 must win.
     */
    @Test
    void concurrent_reservations_never_oversell() throws InterruptedException {
        InventoryService service = new InventoryService();
        service.seed("SKU-1", 20);

        int threadCount = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficientStock = new AtomicInteger();

        for (int i = 0; i < threadCount; i++) {
            pool.submit(() -> {
                try {
                    startGate.await();
                    ReservationResult result = service.reserve("SKU-1", 1);
                    if (result.outcome() == ReservationResult.Outcome.SUCCESS) {
                        successes.incrementAndGet();
                    } else if (result.outcome() == ReservationResult.Outcome.INSUFFICIENT_STOCK) {
                        insufficientStock.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown();
        boolean finished = doneLatch.await(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(finished).isTrue();
        assertThat(successes.get()).isEqualTo(20);
        assertThat(insufficientStock.get()).isEqualTo(30);
        assertThat(service.getStock("SKU-1").availableQuantity()).isEqualTo(0);
    }
}
