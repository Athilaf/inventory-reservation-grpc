package com.athilaf.portfolio.inventory.config;

import com.athilaf.portfolio.inventory.grpc.InventoryGrpcService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Starts the plain grpc-java server as a Spring-managed lifecycle bean
 * instead of pulling in a third-party Spring/gRPC starter — fewer moving
 * version-compatibility parts, same result: the server comes up with the
 * application context and shuts down cleanly with it.
 */
@Component
public class GrpcServerLifecycle implements SmartLifecycle {

    private final InventoryGrpcService inventoryGrpcService;
    private final int port;

    private Server server;

    public GrpcServerLifecycle(InventoryGrpcService inventoryGrpcService,
                                @Value("${grpc.server.port:9090}") int port) {
        this.inventoryGrpcService = inventoryGrpcService;
        this.port = port;
    }

    @Override
    public void start() {
        try {
            server = ServerBuilder.forPort(port)
                    .addService(inventoryGrpcService)
                    .build()
                    .start();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start gRPC server on port " + port, e);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
        }
    }

    @Override
    public boolean isRunning() {
        return server != null && !server.isShutdown();
    }
}
