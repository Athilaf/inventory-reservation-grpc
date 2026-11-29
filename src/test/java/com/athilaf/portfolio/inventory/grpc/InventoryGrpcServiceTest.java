package com.athilaf.portfolio.inventory.grpc;

import com.athilaf.portfolio.inventory.domain.InventoryService;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Exercises the actual RPC layer (request/response mapping, status codes)
 * over an in-process server and channel — grpc-java's own recommended
 * pattern for testing a service without binding a real network port.
 */
class InventoryGrpcServiceTest {

    private Server server;
    private ManagedChannel channel;
    private InventoryServiceGrpc.InventoryServiceBlockingStub stub;

    @BeforeEach
    void setUp() throws IOException {
        InventoryService domainService = new InventoryService();
        domainService.seed("SKU-1", 10);

        String serverName = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(new InventoryGrpcService(domainService))
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(serverName)
                .directExecutor()
                .build();
        stub = InventoryServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void reserveStock_succeeds_when_enough_quantity() {
        ReserveResponse response = stub.reserveStock(ReserveRequest.newBuilder()
                .setSku("SKU-1")
                .setQuantity(4)
                .build());

        assertThat(response.getSuccess()).isTrue();
        assertThat(response.getRemainingQuantity()).isEqualTo(6);
    }

    @Test
    void reserveStock_reports_insufficient_stock_without_throwing() {
        ReserveResponse response = stub.reserveStock(ReserveRequest.newBuilder()
                .setSku("SKU-1")
                .setQuantity(50)
                .build());

        assertThat(response.getSuccess()).isFalse();
        assertThat(response.getMessage()).isEqualTo("insufficient stock");
        assertThat(response.getRemainingQuantity()).isEqualTo(10);
    }

    @Test
    void reserveStock_unknown_sku_returns_NOT_FOUND_status() {
        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class, () -> stub.reserveStock(ReserveRequest.newBuilder()
                .setSku("NOPE")
                .setQuantity(1)
                .build()));

        assertThat(ex.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
    }

    @Test
    void releaseStock_increments_available_quantity() {
        stub.reserveStock(ReserveRequest.newBuilder().setSku("SKU-1").setQuantity(4).build());

        ReleaseResponse response = stub.releaseStock(ReleaseRequest.newBuilder()
                .setSku("SKU-1")
                .setQuantity(2)
                .build());

        assertThat(response.getSuccess()).isTrue();
        assertThat(response.getRemainingQuantity()).isEqualTo(8);
    }

    @Test
    void getStock_returns_current_quantity_and_version() {
        stub.reserveStock(ReserveRequest.newBuilder().setSku("SKU-1").setQuantity(3).build());

        StockResponse response = stub.getStock(GetStockRequest.newBuilder().setSku("SKU-1").build());

        assertThat(response.getSku()).isEqualTo("SKU-1");
        assertThat(response.getAvailableQuantity()).isEqualTo(7);
        assertThat(response.getVersion()).isEqualTo(1);
    }
}
