package com.athilaf.portfolio.inventory.domain;

import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stock reservation with optimistic concurrency control — no external lock,
 * no database. {@link ConcurrentHashMap#replace(Object, Object, Object)} is
 * an atomic compare-and-swap: a losing thread simply re-reads the current
 * record and retries, instead of overselling (two reservations both reading
 * "10 available" and both succeeding) or silently dropping one thread's
 * update (the classic lost-update bug of read-then-write without a version
 * check).
 */
public class InventoryService {

    private static final int MAX_RETRIES = 5;

    private final ConcurrentHashMap<String, StockRecord> stock = new ConcurrentHashMap<>();

    public void seed(String sku, int quantity) {
        stock.put(sku, new StockRecord(quantity, 0));
    }

    public StockRecord getStock(String sku) {
        StockRecord record = stock.get(sku);
        if (record == null) {
            throw new NoSuchElementException("Unknown SKU: " + sku);
        }
        return record;
    }

    public ReservationResult reserve(String sku, int quantity) {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            StockRecord current = getStock(sku);
            if (current.availableQuantity() < quantity) {
                return ReservationResult.insufficientStock(current.availableQuantity());
            }
            StockRecord updated = new StockRecord(current.availableQuantity() - quantity, current.version() + 1);
            if (stock.replace(sku, current, updated)) {
                return ReservationResult.success(updated.availableQuantity());
            }
            // Lost the race against a concurrent writer — current is stale,
            // loop re-reads the fresh record and retries.
        }
        return ReservationResult.concurrencyConflict();
    }

    public ReservationResult release(String sku, int quantity) {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            StockRecord current = getStock(sku);
            StockRecord updated = new StockRecord(current.availableQuantity() + quantity, current.version() + 1);
            if (stock.replace(sku, current, updated)) {
                return ReservationResult.success(updated.availableQuantity());
            }
        }
        return ReservationResult.concurrencyConflict();
    }
}
