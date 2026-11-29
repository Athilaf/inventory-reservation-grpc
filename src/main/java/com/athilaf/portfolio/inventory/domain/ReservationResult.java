package com.athilaf.portfolio.inventory.domain;

public record ReservationResult(Outcome outcome, int remainingQuantity) {

    public enum Outcome {
        SUCCESS,
        INSUFFICIENT_STOCK,
        CONCURRENCY_CONFLICT
    }

    public static ReservationResult success(int remainingQuantity) {
        return new ReservationResult(Outcome.SUCCESS, remainingQuantity);
    }

    public static ReservationResult insufficientStock(int remainingQuantity) {
        return new ReservationResult(Outcome.INSUFFICIENT_STOCK, remainingQuantity);
    }

    public static ReservationResult concurrencyConflict() {
        return new ReservationResult(Outcome.CONCURRENCY_CONFLICT, -1);
    }
}
