package com.athilaf.portfolio.inventory.grpc;

import com.athilaf.portfolio.inventory.domain.InventoryService;
import com.athilaf.portfolio.inventory.domain.ReservationResult;
import com.athilaf.portfolio.inventory.domain.StockRecord;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import java.util.NoSuchElementException;

/**
 * Thin adapter: maps domain results onto gRPC responses/status codes.
 * No business logic lives here — {@link InventoryService} is fully
 * testable (and tested) without a gRPC server in the picture at all.
 */
public class InventoryGrpcService extends InventoryServiceGrpc.InventoryServiceImplBase {

    private final InventoryService inventoryService;

    public InventoryGrpcService(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @Override
    public void reserveStock(ReserveRequest request, StreamObserver<ReserveResponse> responseObserver) {
        try {
            ReservationResult result = inventoryService.reserve(request.getSku(), request.getQuantity());
            responseObserver.onNext(toReserveResponse(result));
            responseObserver.onCompleted();
        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
        }
    }

    @Override
    public void releaseStock(ReleaseRequest request, StreamObserver<ReleaseResponse> responseObserver) {
        try {
            ReservationResult result = inventoryService.release(request.getSku(), request.getQuantity());
            responseObserver.onNext(ReleaseResponse.newBuilder()
                    .setSuccess(result.outcome() == ReservationResult.Outcome.SUCCESS)
                    .setRemainingQuantity(result.remainingQuantity())
                    .build());
            responseObserver.onCompleted();
        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
        }
    }

    @Override
    public void getStock(GetStockRequest request, StreamObserver<StockResponse> responseObserver) {
        try {
            StockRecord record = inventoryService.getStock(request.getSku());
            responseObserver.onNext(StockResponse.newBuilder()
                    .setSku(request.getSku())
                    .setAvailableQuantity(record.availableQuantity())
                    .setVersion(record.version())
                    .build());
            responseObserver.onCompleted();
        } catch (NoSuchElementException e) {
            responseObserver.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
        }
    }

    private ReserveResponse toReserveResponse(ReservationResult result) {
        return switch (result.outcome()) {
            case SUCCESS -> ReserveResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("reserved")
                    .setRemainingQuantity(result.remainingQuantity())
                    .build();
            case INSUFFICIENT_STOCK -> ReserveResponse.newBuilder()
                    .setSuccess(false)
                    .setMessage("insufficient stock")
                    .setRemainingQuantity(result.remainingQuantity())
                    .build();
            case CONCURRENCY_CONFLICT -> ReserveResponse.newBuilder()
                    .setSuccess(false)
                    .setMessage("too much contention, retry")
                    .setRemainingQuantity(-1)
                    .build();
        };
    }
}
